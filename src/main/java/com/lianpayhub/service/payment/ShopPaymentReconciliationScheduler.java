package com.lianpayhub.service.payment;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.domain.log.PaymentEventOperatorType;
import com.lianpayhub.domain.log.PaymentEventType;
import com.lianpayhub.domain.payment.PayChannel;
import com.lianpayhub.domain.payment.PayStatus;
import com.lianpayhub.repository.PaymentOrderRepository;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "lianpayhub.payment.shop-reconciliation-enabled", havingValue = "true",
        matchIfMissing = true)
public class ShopPaymentReconciliationScheduler {
    private static final Logger log = LoggerFactory.getLogger(ShopPaymentReconciliationScheduler.class);
    private final PaymentOrderRepository orders;
    private final PaymentService payments;

    public ShopPaymentReconciliationScheduler(PaymentOrderRepository orders, PaymentService payments) {
        this.orders = orders;
        this.payments = payments;
    }

    @Scheduled(fixedDelayString = "${lianpayhub.payment.shop-reconciliation-delay-ms:60000}",
            initialDelayString = "${lianpayhub.payment.shop-reconciliation-delay-ms:60000}")
    public void reconcileExpiredOrders() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime retryBefore = now.minusMinutes(15);
        for (Long id : orders.findShopReconciliationCandidates(PayChannel.ALIPAY, PayStatus.PENDING,
                PayStatus.CANCELLED, PaymentEventType.ORDER_CLOSED, PaymentEventOperatorType.SYSTEM,
                now.minusDays(1), now, retryBefore, PageRequest.of(0, 10))) {
            try {
                if (orders.claimShopReconciliation(id, now, retryBefore) == 1) {
                    payments.reconcileShopOrder(id, PaymentEventOperatorType.SYSTEM, null);
                }
            } catch (BusinessException ex) {
                log.debug("Shop payment reconciliation did not complete for order {}: {}", id, ex.getMessage());
            } catch (RuntimeException ex) {
                log.warn("Shop payment reconciliation failed for order {}", id, ex);
            }
        }
    }
}
