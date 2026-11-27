package com.lianpayhub.service.ai;

import com.lianpayhub.domain.ai.AiChatRequestRecord;
import com.lianpayhub.repository.AiChatRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiChatRequestStore {
    private final AiChatRequestRepository repository;
    public AiChatRequestStore(AiChatRequestRepository repository) { this.repository = repository; }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AiChatRequestRecord reserve(Long userId, String appId, String key, String hash) {
        return repository.saveAndFlush(
                new AiChatRequestRecord(userId, appId, key, java.util.UUID.randomUUID().toString(), hash));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(Long userId, String appId, String requestId, int code, String message, boolean uncertain) {
        repository.findByUserIdAndAppIdAndRequestId(userId, appId, requestId)
                .ifPresent(record -> record.fail(code, message, uncertain));
    }
}
