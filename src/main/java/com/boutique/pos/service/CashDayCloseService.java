package com.boutique.pos.service;

import com.boutique.pos.model.CashCut;
import com.boutique.pos.model.CashCutStatus;
import com.boutique.pos.model.CashDayReport;
import com.boutique.pos.model.CashRegister;
import com.boutique.pos.repository.CashCutRepository;
import com.boutique.pos.repository.CashRegisterRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fin de día de las cajas. Cada caja reporta, en un solo correo con un solo Excel, sus
 * cortes desde su último fin de día (los traspasos del día más el corte final) y queda
 * bloqueada hasta el siguiente día. El reporte se guarda y se envía con reintentos (ver
 * {@link CashDayReportService}).
 * <ul>
 *   <li>{@link #finishDay}: lo dispara el botón "Corte de fin de día" de una caja.</li>
 *   <li>{@link #runScheduledDayEnd}: lo dispara el job programado — reporta las cajas que
 *   tengan cortes sin reportar y vuelve a abrir todas las cajas.</li>
 * </ul>
 * Si el job está apagado o falla, una caja bloqueada se reabre sola al cambiar de día (ver
 * {@link #isDayClosed}).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CashDayCloseService {

    private final EntityLocks entityLocks;
    private final CashRegisterRepository registerRepository;
    private final CashCutRepository cashCutRepository;
    private final CashDayReportService reportService;

    /** {@code true} si la caja hizo su fin de día y todavía no se reabre (ni por el job ni por cambio de día). */
    public static boolean isDayClosed(CashRegister r) {
        return Boolean.TRUE.equals(r.getDayClosed()) && r.getLastDayCloseAt() != null
                && !r.getLastDayCloseAt().toLocalDate().isBefore(LocalDate.now());
    }

    /**
     * Fin de día de una caja: manda el reporte de sus cortes desde su último fin de día (o
     * desde el inicio del día, la primera vez) y la bloquea. Corre en la misma transacción
     * que el cierre del corte final, así que ese corte ya va incluido.
     *
     * @return cuántos cortes se reportaron
     */
    @Transactional
    public int finishDay(Long registerId) {
        CashRegister r = registerRepository.findByIdForUpdate(registerId).map(entityLocks::fresh).orElseThrow();
        LocalDateTime since = reportedUntil(r);
        List<CashCut> cuts = unreportedCuts(r);
        r.setLastDayCloseAt(LocalDateTime.now());
        r.setDayClosed(true);
        registerRepository.save(r);
        // La tienda del corte (EAGER, entidad real) y no la de la caja (proxy LAZY).
        if (!cuts.isEmpty()) reportService.create(cuts.get(0).getTienda(), r, cuts, since, CashDayReport.Trigger.MANUAL);
        return cuts.size();
    }

    /**
     * Lo que hace el job al llegar la hora programada (después de cerrar los cortes que
     * seguían abiertos): reporta cada caja que tenga cortes sin reportar, reporta los cortes
     * del día que no tienen caja (anteriores a las cajas) y vuelve a abrir todas las cajas.
     */
    @Transactional
    public void runScheduledDayEnd() {
        for (CashRegister r : registerRepository.findAll()) {
            try {
                List<CashCut> cuts = unreportedCuts(r);
                if (!cuts.isEmpty()) {
                    reportService.create(cuts.get(0).getTienda(), r, cuts, reportedUntil(r), CashDayReport.Trigger.SCHEDULED);
                    r.setLastDayCloseAt(LocalDateTime.now());
                }
                r.setDayClosed(false);
                registerRepository.save(r);
            } catch (RuntimeException e) {
                log.error("Fin de día programado: no se pudo procesar la caja #{}: {}", r.getId(), e.getMessage());
            }
        }
        LocalDateTime start = LocalDate.now().atStartOfDay();
        List<CashCut> legacy = cashCutRepository.findByCashRegisterIsNullAndStatusAndClosedAtBetween(
                CashCutStatus.CLOSED, start, start.plusDays(1));
        reportWithoutRegister(legacy, CashDayReport.Trigger.SCHEDULED);
    }

    /**
     * Cortes sin caja (anteriores a las cajas): un reporte por tienda. Se saltan los que ya
     * salieron en un reporte (p. ej. su propio corte de fin de día).
     */
    public void reportWithoutRegister(List<CashCut> cuts, CashDayReport.Trigger trigger) {
        Map<Long, List<CashCut>> byTienda = new LinkedHashMap<>();
        for (CashCut cut : cuts) {
            if (cut.getTienda() == null || cut.getDayReport() != null) continue;
            byTienda.computeIfAbsent(cut.getTienda().getId(), k -> new ArrayList<>()).add(cut);
        }
        for (List<CashCut> group : byTienda.values()) {
            LocalDateTime since = group.get(0).getClosedAt().toLocalDate().atStartOfDay();
            reportService.create(group.get(0).getTienda(), null, group, since, trigger);
        }
    }

    private List<CashCut> unreportedCuts(CashRegister r) {
        return cashCutRepository.findClosedByRegisterSince(r.getId(), reportedUntil(r));
    }

    /** Hasta dónde llegó el último reporte de la caja (o el inicio del día, la primera vez). */
    private static LocalDateTime reportedUntil(CashRegister r) {
        return r.getLastDayCloseAt() != null ? r.getLastDayCloseAt() : LocalDate.now().atStartOfDay();
    }
}
