package com.lianpayhub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.domain.ai.AiChatRequestRecord;
import com.lianpayhub.repository.AiChatRequestRepository;
import com.lianpayhub.service.ai.AiChatRequestStore;
import com.lianpayhub.service.ai.AiEmbeddingExecutionService;
import com.lianpayhub.service.ai.AiEmbeddingIdempotencyService;
import com.lianpayhub.service.ai.AiEmbeddingResult;
import com.lianpayhub.web.api.AiEmbeddingRequest;
import java.util.Collections;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiEmbeddingIdempotencyServiceTest {
    @Test void successfulRetryReturnsStoredVectorWithoutSecondExecution() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        AiChatRequestStore store = mock(AiChatRequestStore.class);
        AiChatRequestRepository records = mock(AiChatRequestRepository.class);
        AiEmbeddingExecutionService execution = mock(AiEmbeddingExecutionService.class);
        AiEmbeddingIdempotencyService service = new AiEmbeddingIdempotencyService(store, records, execution, mapper);
        AiEmbeddingRequest request = mapper.readValue(
                "{\"appId\":\"app-a\",\"model\":\"text-embedding-3-small\",\"input\":\"hello\"}", AiEmbeddingRequest.class);
        AiChatRequestRecord record = new AiChatRequestRecord(7L, "app-a", "embedding:key-1", "request-1", "pending");
        when(store.reserve(eq(7L), eq("app-a"), eq("embedding:key-1"), anyString()))
                .thenReturn(record).thenThrow(new DataIntegrityViolationException("duplicate"));
        AiEmbeddingResult vector = new AiEmbeddingResult("list", Collections.singletonList(
                new AiEmbeddingResult.Vector(0, Collections.singletonList(0.1))), "text-embedding-3-small",
                new AiEmbeddingResult.Usage(2, 2), "request-1", 42L, "acedata",
                new AiEmbeddingResult.Billing("AI_POINT", new java.math.BigDecimal("0.0273"),
                        new java.math.BigDecimal("99.9727"), null, null));
        when(execution.execute(7L, "request-1", request)).thenReturn(vector);

        assertSame(vector, service.embed(7L, request, "key-1"));
        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(store).reserve(eq(7L), eq("app-a"), eq("embedding:key-1"), hash.capture());
        ReflectionTestUtils.setField(record, "payloadHash", hash.getValue());
        record.succeed(mapper.writeValueAsString(vector));
        when(records.findByUserIdAndAppIdAndIdempotencyKey(7L, "app-a", "embedding:key-1"))
                .thenReturn(Optional.of(record));

        assertEquals(mapper.valueToTree(vector), mapper.valueToTree(service.embed(7L, request, "key-1")));
        verify(execution, times(1)).execute(7L, "request-1", request);
        assertEquals("SUCCEEDED", service.status(7L, "app-a", "key-1").getStatus());
    }

    @Test void rejectsEmptyInputBeforeReservingOrCharging() throws Exception {
        AiChatRequestStore store = mock(AiChatRequestStore.class);
        AiEmbeddingExecutionService execution = mock(AiEmbeddingExecutionService.class);
        AiEmbeddingIdempotencyService service = new AiEmbeddingIdempotencyService(store,
                mock(AiChatRequestRepository.class), execution, new ObjectMapper());
        AiEmbeddingRequest request = new ObjectMapper().readValue(
                "{\"appId\":\"app-a\",\"model\":\"text-embedding-3-small\",\"input\":[]}", AiEmbeddingRequest.class);
        assertThrows(BusinessException.class, () -> service.embed(7L, request, "key-1"));
        verifyNoInteractions(store, execution);
    }
}
