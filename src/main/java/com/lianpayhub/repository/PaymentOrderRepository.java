package com.lianpayhub.repository;

import com.lianpayhub.domain.payment.PaymentOrder;
import com.lianpayhub.domain.payment.PayStatus;
import com.lianpayhub.domain.payment.PayChannel;
import com.lianpayhub.domain.log.PaymentEventType;
import com.lianpayhub.domain.log.PaymentEventOperatorType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface PaymentOrderRepository extends JpaRepository<PaymentOrder, Long> {
    @Query("select o.id from PaymentOrder o where o.payChannel = :channel and o.shopPlanId is not null "
            + "and o.expireAt between :oldest and :now and "
            + "(o.lastReconcileAt is null or o.lastReconcileAt <= :retryBefore) "
            + "and (o.payStatus = :pending or (o.payStatus = :cancelled and exists "
            + "(select e.id from PaymentEventLog e where e.orderId = o.id and e.eventType = :closed "
            + "and e.operatorType = :system))) order by o.lastReconcileAt asc, o.expireAt asc, o.id asc")
    List<Long> findShopReconciliationCandidates(@Param("channel") PayChannel channel,
            @Param("pending") PayStatus pending, @Param("cancelled") PayStatus cancelled,
            @Param("closed") PaymentEventType closed, @Param("system") PaymentEventOperatorType system,
            @Param("oldest") LocalDateTime oldest, @Param("now") LocalDateTime now,
            @Param("retryBefore") LocalDateTime retryBefore, Pageable limit);

    @Transactional
    @Modifying
    @Query("update PaymentOrder o set o.lastReconcileAt = :now where o.id = :id "
            + "and (o.lastReconcileAt is null or o.lastReconcileAt <= :retryBefore)")
    int claimShopReconciliation(@Param("id") Long id, @Param("now") LocalDateTime now,
                                @Param("retryBefore") LocalDateTime retryBefore);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from PaymentOrder o where o.id = ?1")
    Optional<PaymentOrder> lockById(Long id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from PaymentOrder o where o.orderNo = ?1")
    Optional<PaymentOrder> lockByOrderNo(String orderNo);

    Optional<PaymentOrder> findByOrderNo(String orderNo);

    Optional<PaymentOrder> findByAppIdAndUserIdAndShopRequestKey(String appId, Long userId, String key);
    Page<PaymentOrder> findByAppId(String appId, Pageable pageable);
    Page<PaymentOrder> findByUserId(Long userId, Pageable pageable);
    @Query("select count(o) from PaymentOrder o where o.appId=?1 and o.userId=?2 and o.shopProductId=?3 "
            + "and o.payStatus=?4 and (o.expireAt>?5 or o.manualPaymentReportedAt is not null)")
    long countOpenShopOrders(String appId, Long userId, Long shopProductId, PayStatus payStatus, LocalDateTime now);
    @Query("select case when count(o) > 0 then true else false end from PaymentOrder o "
            + "where o.shopProductId = ?1 or o.catalogProductId = ?1")
    boolean existsByShopProductId(Long productId);

    boolean existsByShopPlanIdOrCatalogPlanId(Long shopPlanId, Long catalogPlanId);

    @Query("select distinct coalesce(o.shopPlanId, o.catalogPlanId) from PaymentOrder o "
            + "where o.shopProductId = ?1 or o.catalogProductId = ?1")
    List<Long> findOrderedPlanIds(Long productId);
    @Query("select o from PaymentOrder o where o.appId = :appId and o.userId = :userId "
            + "and (o.shopPlanId is not null or o.payProvider = 'manual-shop') "
            + "and (:status is null or o.payStatus = :status) "
            + "and (:permanent is null or o.permanentMembership = :permanent) "
            + "and (:pointsOrder is null or (:pointsOrder = true and o.aiCreditAmount > 0) "
            + "or (:pointsOrder = false and (o.aiCreditAmount is null or o.aiCreditAmount <= 0))) "
            + "order by o.id desc")
    Page<PaymentOrder> findShopOrders(@Param("appId") String appId, @Param("userId") Long userId,
            @Param("pointsOrder") Boolean pointsOrder, @Param("permanent") Boolean permanent,
            @Param("status") PayStatus status, Pageable pageable);
    @Query("select o from PaymentOrder o where o.appId = ?1 and o.userId = ?2 "
            + "and o.shopPlanId is not null and o.payStatus = 'PENDING' "
            + "and (o.expireAt >= ?3 or o.manualPaymentReportedAt is not null) "
            + "order by case when o.manualPaymentReportedAt is null then 0 else 1 end, o.id desc")
    List<PaymentOrder> findLiveShopOrders(String appId, Long userId, LocalDateTime now, Pageable pageable);

    @Query("select count(o) from PaymentOrder o where o.appId = :app and o.userId = :user "
            + "and (o.shopPlanId = :plan or o.catalogPlanId = :plan) and o.payStatus = 'PENDING' "
            + "and (o.expireAt >= :now or o.manualPaymentReportedAt is not null)")
    long countLivePlanOrders(@Param("app") String appId, @Param("user") Long userId,
                             @Param("plan") Long planId, @Param("now") LocalDateTime now);

    @Query("select count(o) from PaymentOrder o where o.appId = :app and o.userId = :user "
            + "and (o.shopProductId = :product or o.catalogProductId = :product) "
            + "and (:plan is null or o.shopPlanId = :plan or o.catalogPlanId = :plan) "
            + "and (:excluded is null or o.id <> :excluded) "
            + "and (o.paidAt is not null or (o.payStatus = 'PENDING' "
            + "and (o.expireAt >= :now or o.manualPaymentReportedAt is not null)))")
    long countReservedPurchases(@Param("app") String appId, @Param("user") Long userId,
            @Param("product") Long productId, @Param("plan") Long planId,
            @Param("excluded") Long excludedId, @Param("now") LocalDateTime now);

    Page<PaymentOrder> findByUserIdAndPayStatus(Long userId, PayStatus payStatus, Pageable pageable);
    List<PaymentOrder> findTop10ByUserIdOrderByIdDesc(Long userId);

    @Query("select o from PaymentOrder o " +
            "left join DeviceInfo d on d.id = o.deviceId " +
            "left join UserInfo u on u.id = o.userId " +
            "where (?1 is null or ?1 = '' or o.appId = ?1) " +
            "and (?2 is null or ?2 = '' " +
            "or lower(o.orderNo) like lower(concat('%', ?2, '%')) " +
            "or lower(coalesce(o.tradeNo, '')) like lower(concat('%', ?2, '%')) " +
            "or lower(coalesce(o.channelOrderNo, '')) like lower(concat('%', ?2, '%')) " +
            "or lower(coalesce(d.deviceCode, '')) like lower(concat('%', ?2, '%')) " +
            "or lower(coalesce(u.mobile, '')) like lower(concat('%', ?2, '%'))) ")
    Page<PaymentOrder> search(String appId, String keyword, Pageable pageable);

    List<PaymentOrder> findTop10ByAppIdOrderByIdDesc(String appId);
    List<PaymentOrder> findTop10ByDeviceIdOrderByIdDesc(Long deviceId);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    List<PaymentOrder> findTop100ByPayStatusAndExpireAtBeforeAndManualPaymentReportedAtIsNullOrderByExpireAtAsc(
            PayStatus payStatus, LocalDateTime expireAt);
    long countByAppId(String appId);
    long countByUserId(Long userId);
    void deleteByAppId(String appId);
    long countByDeviceId(Long deviceId);
    long countByUserIdAndPayStatus(Long userId, PayStatus payStatus);
    long countByAppIdAndPayStatus(String appId, PayStatus payStatus);
    long countByDeviceIdAndPayStatus(Long deviceId, PayStatus payStatus);
    long countByPayStatus(PayStatus payStatus);

    @Query("select coalesce(sum(o.amountCents), 0) from PaymentOrder o where o.payStatus = ?1")
    Long sumAmountCentsByPayStatus(PayStatus payStatus);

    @Query("select coalesce(sum(o.amountCents), 0) from PaymentOrder o where o.appId = ?1 and o.payStatus = ?2")
    Long sumAmountCentsByAppIdAndPayStatus(String appId, PayStatus payStatus);

    @Query("select coalesce(sum(o.amountCents), 0) from PaymentOrder o where o.userId = ?1 and o.payStatus = ?2")
    Long sumAmountCentsByUserIdAndPayStatus(Long userId, PayStatus payStatus);

    @Query("select coalesce(sum(o.amountCents), 0) from PaymentOrder o where o.deviceId = ?1 and o.payStatus = ?2")
    Long sumAmountCentsByDeviceIdAndPayStatus(Long deviceId, PayStatus payStatus);

    long countByCreatedAtBetween(LocalDateTime start, LocalDateTime end);
    long countByUserIdAndCreatedAtBetween(Long userId, LocalDateTime start, LocalDateTime end);
    long countByAppIdAndCreatedAtBetween(String appId, LocalDateTime start, LocalDateTime end);
    long countByPayStatusAndPaidAtBetween(PayStatus payStatus, LocalDateTime start, LocalDateTime end);
    long countByUserIdAndPayStatusAndPaidAtBetween(Long userId, PayStatus payStatus, LocalDateTime start, LocalDateTime end);
    long countByAppIdAndPayStatusAndPaidAtBetween(String appId, PayStatus payStatus, LocalDateTime start, LocalDateTime end);

    @Query("select coalesce(sum(o.amountCents), 0) from PaymentOrder o where o.payStatus = ?1 and o.paidAt >= ?2 and o.paidAt < ?3")
    Long sumAmountCentsByPayStatusAndPaidAtBetween(PayStatus payStatus, LocalDateTime start, LocalDateTime end);

    @Query("select coalesce(sum(o.amountCents), 0) from PaymentOrder o where o.appId = ?1 and o.payStatus = ?2 and o.paidAt >= ?3 and o.paidAt < ?4")
    Long sumAmountCentsByAppIdAndPayStatusAndPaidAtBetween(String appId, PayStatus payStatus, LocalDateTime start, LocalDateTime end);

    @Query("select coalesce(sum(o.amountCents), 0) from PaymentOrder o where o.userId = ?1 and o.payStatus = ?2 and o.paidAt >= ?3 and o.paidAt < ?4")
    Long sumAmountCentsByUserIdAndPayStatusAndPaidAtBetween(Long userId, PayStatus payStatus, LocalDateTime start, LocalDateTime end);

    @Query("select o.appId, count(o), " +
            "sum(case when o.payStatus = ?1 then 1 else 0 end), " +
            "coalesce(sum(case when o.payStatus = ?1 then o.amountCents else 0 end), 0) " +
            "from PaymentOrder o group by o.appId")
    List<Object[]> summarizeByApp(PayStatus paidStatus);

    @Query("select o.payChannel, count(o), " +
            "sum(case when o.payStatus = ?1 then 1 else 0 end), " +
            "coalesce(sum(case when o.payStatus = ?1 then o.amountCents else 0 end), 0) " +
            "from PaymentOrder o group by o.payChannel")
    List<Object[]> summarizeByPayChannel(PayStatus paidStatus);

    @Query("select o.payChannel, count(o), sum(case when o.payStatus = ?1 then 1 else 0 end), "
            + "coalesce(sum(case when o.payStatus = ?1 then o.amountCents else 0 end), 0) "
            + "from PaymentOrder o where o.appId = ?2 group by o.payChannel")
    List<Object[]> summarizeAppByPayChannel(PayStatus paidStatus, String appId);
}
