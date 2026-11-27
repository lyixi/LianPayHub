package com.lianpayhub.repository;

import com.lianpayhub.domain.ai.AiChatRequestRecord;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiChatRequestRepository extends JpaRepository<AiChatRequestRecord, Long> {
    Optional<AiChatRequestRecord> findByUserIdAndAppIdAndIdempotencyKey(Long userId, String appId, String idempotencyKey);
    Optional<AiChatRequestRecord> findByUserIdAndAppIdAndRequestId(Long userId, String appId, String requestId);
}
