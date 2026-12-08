package com.lianpayhub.service.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.ai.AiChatRequestRecord;
import com.lianpayhub.repository.AiChatRequestRepository;
import com.lianpayhub.web.api.AiChatRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiChatExecutionService {
    private final AiGatewayService gateway;
    private final AiChatRequestRepository repository;
    private final AiModelSelectionService modelSelectionService;
    private final ObjectMapper mapper;
    private final AiPointService points;
    public AiChatExecutionService(AiGatewayService gateway, AiChatRequestRepository repository,
                                  AiModelSelectionService modelSelectionService, ObjectMapper mapper, AiPointService points) {
        this.gateway = gateway; this.repository = repository;
        this.modelSelectionService = modelSelectionService; this.mapper = mapper;
        this.points = points;
    }

    @Transactional
    public AiChatResult execute(Long userId, String requestId, AiChatRequest request) {
        AiChatRequestRecord record = repository.findByUserIdAndAppIdAndRequestId(userId, request.appId(), requestId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "AI 请求不存在"));
        AiModelSelection selection = modelSelectionService.resolveForChat(userId, request.appId(),
                request.providerCode(), request.platformId(), request.model());
        AiChatResult result = gateway.chat(userId, request.appId(), selection.getProviderCode(), selection.getPlatformId(),
                selection.getSelectedModel(), request.message(), request.stream(), request.imageUrl(), requestId,
                request)
                .withPlatformId(selection.getPlatformId());
        points.classifyUsage(requestId, request.appId(), request.getFeature());
        try {
            record.succeed(mapper.writeValueAsString(result));
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "AI 响应保存失败");
        }
        return result;
    }
}
