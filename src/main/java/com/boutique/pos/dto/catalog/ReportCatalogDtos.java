package com.boutique.pos.dto.catalog;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Forma común de todos los reportes del catálogo (ver {@code ReportCatalogService}):
 * indicadores, gráficas y una tabla. La misma estructura alimenta la pantalla de
 * "Reportes" y sus exportaciones (CSV, Excel y PDF, ver {@code ReportCatalogExporter}),
 * así lo que se exporta es exactamente lo que se ve en pantalla.
 *
 * <p>Diseño tomado de {@code nexora-hotel-backend} (mismo patrón: un catálogo declarativo
 * de reportes + un endpoint genérico {@code /api/reports/{type}} que arma esta misma forma
 * para cualquiera de ellos), adaptado a los datos propios del POS — no es una copia 1:1,
 * cada reporte de aquí consulta entidades del POS (ventas, apartados, inventario, cortes
 * de caja), no reservaciones de hotel.</p>
 */
public final class ReportCatalogDtos {

    private ReportCatalogDtos() {
    }

    /** Formato de una celda/columna: text, money, count, number, percent, date, datetime. */
    public record Column(String key, String label, String format) {
    }

    /** {@code hint} explica qué representa la cifra, cuando no es obvio por el nombre. */
    public record Metric(String key, String label, Object value, String format, String hint) {
    }

    public record Point(String label, List<Number> values) {
    }

    /** {@code kind}: bar | line. {@code series} nombra cada valor de los puntos. */
    public record Chart(String key, String title, String kind, String format, List<String> series, List<Point> points) {
    }

    /**
     * @param totalRows registros de todo el periodo con los filtros (no solo los de {@code rows})
     * @param page      página de {@code rows} (desde 0)
     * @param pageSize  tamaño de página; 0 = el reporte no se pagina ({@code rows} es todo lo que trae)
     */
    public record Report(String type, String title, String basis, LocalDate from, LocalDate to, String currency,
                          Instant generatedAt, List<Metric> metrics, List<Chart> charts, List<Column> columns,
                          List<Map<String, Object>> rows, int totalRows, boolean truncated, List<String> notes,
                          int page, int pageSize) {
    }

    /**
     * Filtros aceptados; cada reporte usa los que declara en su {@link ReportInfo#filters()}
     * y ninguno de los demás.
     *
     * @param status según el reporte: estado de venta (COMPLETED/CANCELLED) o de apartado
     *               (PENDING/ACTIVE/COMPLETED/CANCELLED/EXPIRED)
     * @param method método de pago (CASH/CARD/TRANSFER)
     * @param movementType tipo de movimiento de inventario (IN/OUT/ADJUSTMENT/SALE)
     * @param page   página de la tabla en pantalla (desde 0); al exportar se ignora
     * @param size   filas por página en pantalla; al exportar se ignora
     */
    public record Filters(LocalDate from, LocalDate to, String status, String method, String movementType,
                          Integer page, Integer size) {
    }

    /** Catálogo de reportes visible para el usuario actual. {@code snapshot} = no depende
     *  de un periodo (situación actual, ej. stock bajo o apartados pendientes ahora mismo). */
    public record ReportInfo(String type, String title, String description, String group, boolean snapshot,
                              List<String> filters) {
    }

    public record ExportFile(String filename, String contentType, byte[] content) {
    }
}
