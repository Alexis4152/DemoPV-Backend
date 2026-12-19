package com.boutique.pos.repository;

import com.boutique.pos.model.Apartado;
import com.boutique.pos.model.ApartadoOrigin;
import com.boutique.pos.model.ApartadoStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Repositorio de {@link Apartado}. */
public interface ApartadoRepository extends JpaRepository<Apartado, Long> {

    /**
     * Resuelve un apartado por su folio (consecutivo por tienda) dentro de una tienda en
     * particular — usado por la consulta/cancelación pública ({@code
     * ApartadoService#resolveAndVerifyPublicApartado}), que ya conoce la tienda por el slug
     * de la URL y nunca debe confiar en el folio por sí solo (dos tiendas pueden compartir
     * el mismo número).
     */
    Optional<Apartado> findByTiendaIdAndFolio(Long tiendaId, Long folio);

    /** El apartado que se completó con esta venta (su venta final), si la hay. */
    Optional<Apartado> findBySaleId(Long saleId);

    /**
     * Búsqueda paginada de apartados con filtros combinables, acotada a la tienda del
     * actor. {@code tiendaId} nulo indica SUPER_ADMIN viendo todas las tiendas; {@code
     * status} y {@code q} nulos no filtran; {@code from}/{@code to} siempre llegan con un
     * valor real (nunca null, ver {@code ApartadoService#search}) por la misma limitación
     * de Postgres con parámetros timestamp nulos que ya documentan {@code
     * SaleRepository}/{@code CashCutRepository}.
     *
     * <p>{@code q} es una búsqueda de texto libre (parcial, sin distinguir mayúsculas)
     * contra nombre y teléfono del cliente, O el nombre de cualquier producto de sus
     * líneas — así un cajero puede buscar "Juan" o "Anillo" con el mismo campo, sin tener
     * que saber de antemano si lo que recuerda es el cliente o el producto. El de producto
     * usa un {@code EXISTS} (no un {@code JOIN}) a propósito: así no duplica filas de
     * {@code Apartado} cuando el apartado tiene varias líneas, y no complica la paginación
     * con {@code DISTINCT} + fetch join.</p>
     *
     * <p>{@code folio} filtra por coincidencia exacta (no parcial, a diferencia de
     * {@code q}) — lo usa el enlace "apartado #N" de Sales.jsx para llevar directo a ESE
     * apartado desde el historial de ventas de un anticipo/saldo, sin que un número corto
     * (ej. folio 2) también traiga el 12 o el 20 por accidente.</p>
     */
    @Query("SELECT a FROM Apartado a WHERE " +
           "(:tiendaId IS NULL OR a.tienda.id = :tiendaId) " +
           "AND (:status IS NULL OR a.status = :status) " +
           "AND (:origin IS NULL OR a.origin = :origin) " +
           "AND (:folio IS NULL OR a.folio = :folio) " +
           "AND (:review IS NULL OR (:review = true AND a.stockReviewPending = true) " +
           "     OR (:review = false AND (a.stockReviewPending IS NULL OR a.stockReviewPending = false))) " +
           "AND a.requestedAt BETWEEN :from AND :to " +
           "AND (:q IS NULL OR " +
           "     LOWER(a.customerName) LIKE LOWER(CONCAT('%',CAST(:q AS string),'%')) " +
           "     OR LOWER(a.customerPhone) LIKE LOWER(CONCAT('%',CAST(:q AS string),'%')) " +
           "     OR EXISTS (SELECT 1 FROM ApartadoItem i WHERE i.apartado = a AND LOWER(i.productName) LIKE LOWER(CONCAT('%',CAST(:q AS string),'%')))" +
           ")")
    Page<Apartado> search(@Param("tiendaId") Long tiendaId,
                           @Param("status") ApartadoStatus status,
                           @Param("origin") ApartadoOrigin origin,
                           @Param("folio") Long folio,
                           @Param("review") Boolean review,
                           @Param("from") LocalDateTime from,
                           @Param("to") LocalDateTime to,
                           @Param("q") String q,
                           Pageable pageable);

    /** Valor total de los apartados del periodo con ese estado (todos, no una página); para el reporte de Apartados. */
    @Query("SELECT COALESCE(SUM(a.total), 0) FROM Apartado a WHERE " +
           "(:tiendaId IS NULL OR a.tienda.id = :tiendaId) " +
           "AND (:status IS NULL OR a.status = :status) " +
           "AND a.requestedAt BETWEEN :from AND :to")
    java.math.BigDecimal sumTotal(@Param("tiendaId") Long tiendaId,
                                  @Param("status") ApartadoStatus status,
                                  @Param("from") LocalDateTime from,
                                  @Param("to") LocalDateTime to);

    /**
     * Cuenta los apartados {@code PENDING} de una tienda — alimenta el badge del sidebar
     * ("N apartados nuevos"). {@code tiendaId} nulo = todas las tiendas (SUPER_ADMIN).
     */
    @Query("SELECT COUNT(a) FROM Apartado a WHERE a.status = 'PENDING' " +
           "AND (:tiendaId IS NULL OR a.tienda.id = :tiendaId)")
    long countPending(@Param("tiendaId") Long tiendaId);

    /** Apartados vencidos o cancelados por el cliente con el inventario por revisar. */
    @Query("SELECT COUNT(a) FROM Apartado a WHERE a.stockReviewPending = true " +
           "AND (:tiendaId IS NULL OR a.tienda.id = :tiendaId)")
    long countStockReview(@Param("tiendaId") Long tiendaId);

    /** Todos los apartados {@code ACTIVE} cuyo plazo ya venció — usado por {@code ApartadoExpiryJob}. */
    List<Apartado> findAllByStatusAndExpiresAtBefore(ApartadoStatus status, LocalDateTime now);

    /**
     * Anticipos con algún producto sobre pedido que siguen por entregar: activos, o pagados
     * completos que el cliente todavía no recoge (sin importar la fecha). Sin los devueltos.
     */
    @Query("SELECT DISTINCT a FROM Apartado a JOIN a.items i LEFT JOIN i.product p " +
           "WHERE a.tienda.id = :tiendaId AND a.origin = com.boutique.pos.model.ApartadoOrigin.DEPOSIT " +
           "AND a.refundedAt IS NULL AND (i.onOrder = true OR p.isMadeToOrder = true) AND i.deliveredAt IS NULL " +
           "AND (a.status = com.boutique.pos.model.ApartadoStatus.ACTIVE " +
           "     OR (a.status = com.boutique.pos.model.ApartadoStatus.COMPLETED AND a.pendingDelivery = true)) " +
           "ORDER BY a.deliveryDate ASC, a.folio ASC")
    List<Apartado> findOnOrderDeposits(@Param("tiendaId") Long tiendaId);

    /**
     * Los apartados más recientes de una tienda (sin filtrar por teléfono aquí — el
     * teléfono se guarda en texto libre con formatos distintos entre sí, así que esa
     * comparación tolerante se hace en Java, ver {@code ApartadoService#phonesMatch}). Solo
     * usado por {@code ApartadoService#publicApartadoLookupByPhone} ("¿no tienes tu
     * folio?" en la vitrina pública) — el {@code Pageable} acota cuántos candidatos trae
     * para filtrar, no cuántos se le muestran al final al cliente (eso lo recorta el
     * servicio después de filtrar).
     */
    List<Apartado> findByTiendaIdOrderByRequestedAtDesc(Long tiendaId, Pageable pageable);

    /**
     * Piezas de cada producto (de los {@code productIds} dados) ya reclamadas por las
     * solicitudes {@code PENDING} que llegaron ANTES que {@code apartadoId} — estas todavía
     * NO descontaron stock real (eso solo pasa al confirmar), así que sin este dato el
     * stock crudo del producto parece más libre de lo que en realidad está si hay más de
     * una solicitud pendiente compitiendo por él. Usado por {@code
     * ApartadoService#populateAvailableStock} para la pantalla de confirmación.
     *
     * <p>Solo cuenta las anteriores (por orden de llegada), no TODAS las demás: si cada
     * solicitud restara a todas las otras, dos que compiten por la última pieza se
     * descontarían mutuamente y ambas marcarían 0 disponibles aunque la pieza sí exista.
     * Se compara por {@code id} (secuencia de la BD, único y creciente) y no por fecha,
     * para que el desempate sea siempre el mismo aun si llegaron en el mismo instante.</p>
     *
     * @return filas {@code [productId, piezasReclamadas]}
     */
    @Query(value = "SELECT ai.product_id, COALESCE(SUM(ai.quantity), 0) " +
                   "FROM apartado_items ai JOIN apartados a ON a.id = ai.apartado_id " +
                   "WHERE a.status = 'PENDING' AND a.id < :apartadoId AND ai.product_id IN (:productIds) " +
                   "GROUP BY ai.product_id",
           nativeQuery = true)
    List<Object[]> sumPendingQuantityByProductBefore(@Param("apartadoId") Long apartadoId,
                                                       @Param("productIds") List<Long> productIds);

    /** Usado únicamente por {@code TiendaPurgeService} (borrado físico y total de una tienda); sus {@code ApartadoItem} caen con ella (ON DELETE CASCADE). */
    void deleteByTiendaId(Long tiendaId);

    /** Igual que {@code SaleRepository#findByCustomerEmailIgnoreCaseOrCustomerPhone}, para el reporte de datos de Acceso ARCO. */
    List<Apartado> findByCustomerEmailIgnoreCaseOrCustomerPhone(String customerEmail, String customerPhone);
}
