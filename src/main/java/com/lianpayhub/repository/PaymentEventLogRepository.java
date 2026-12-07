package com.lianpayhub.repository;

import com.lianpayhub.domain.log.PaymentEventLog;
import com.lianpayhub.domain.log.PaymentEventType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentEventLogRepository extends JpaRepository<PaymentEventLog, Long> {
    long countByAppId(String appId);
    Page<PaymentEventLog> findByAppId(String appId, Pageable pageable);
    Page<PaymentEventLog> findByOrderId(Long orderId, Pageable pageable);
    Optional<PaymentEventLog> findFirstByOrderIdAndEventTypeOrderByIdDesc(Long orderId, PaymentEventType eventType);
    void deleteByAppId(String appId);
}
