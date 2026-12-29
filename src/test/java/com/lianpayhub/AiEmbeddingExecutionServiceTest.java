package com.lianpayhub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.domain.ai.AiChatRequestRecord;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.domain.ai.AppAiProviderSetting;
import com.lianpayhub.repository.AiChatRequestRepository;
import com.lianpayhub.service.ai.AiEmbeddingExecutionService;
import com.lianpayhub.service.ai.AiEmbeddingResult;
import com.lianpayhub.service.ai.AiModelCatalogService;
import com.lianpayhub.service.ai.AiModelSelectionService;
import com.lianpayhub.service.ai.AiPointService;
import com.lianpayhub.service.ai.provider.AiEmbeddingProviderAdapter;
import com.lianpayhub.web.api.AiEmbeddingRequest;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AiEmbeddingExecutionServiceTest {
    @Test void routesToEnabledAceInstanceAndReturnsVectorWithRequestId() throws Exception {
        AiModelSelectionService selection = mock(AiModelSelectionService.class);
        AiModelCatalogService catalog = mock(AiModelCatalogService.class);
        AiPointService points = mock(AiPointService.class);
        AiEmbeddingProviderAdapter adapter = mock(AiEmbeddingProviderAdapter.class);
        AiChatRequestRepository records = mock(AiChatRequestRepository.class);
        AiEmbeddingExecutionService service = new AiEmbeddingExecutionService(selection, catalog,
                Collections.singletonList(adapter), points, records, new ObjectMapper());
        AiEmbeddingRequest request = new ObjectMapper().readValue(
                "{\"appId\":\"app-a\",\"model\":\"text-embedding-3-small\",\"input\":\"hello\"}", AiEmbeddingRequest.class);
        AiChatRequestRecord record = new AiChatRequestRecord(7L, "app-a", "embedding:key", "request-1", "hash");
        when(records.findByUserIdAndAppIdAndRequestId(7L, "app-a", "request-1")).thenReturn(Optional.of(record));
        AppAiProviderSetting setting = new AppAiProviderSetting("app-a", "acedata", 42L, true, false, false, 0L, 0L, null);
        AiProviderConfig platform = new AiProviderConfig("acedata", "ACE", null, null, "{}", "{}");
        org.springframework.test.util.ReflectionTestUtils.setField(platform, "id", 42L);
        when(selection.requireSettingForType("app-a", null, null, "embedding")).thenReturn(setting);
        when(selection.platform(setting)).thenReturn(platform);
        when(adapter.supports("acedata")).thenReturn(true);
        Map<String, Object> price = Collections.singletonMap("available", true);
        Map<String, Object> model = new HashMap<String, Object>();
        model.put("id", "text-embedding-3-small"); model.put("type", "embedding");
        model.put("provider", "acedata"); model.put("pricing", price);
        when(catalog.list("app-a", null, 42L)).thenReturn(Collections.singletonList(model));
        Map<String, Object> upstream = new HashMap<String, Object>();
        upstream.put("data", Collections.singletonList(Collections.singletonMap("embedding", Collections.singletonList(0.1))));
        upstream.put("usage", Collections.singletonMap("prompt_tokens", 2));
        upstream.put("_billing", Collections.singletonMap("pointsCharged", 1));
        when(adapter.embed(eq(7L), eq("app-a"), eq(platform), anyMap(), eq("request-1"))).thenReturn(upstream);
        when(points.balance(7L, "app-a")).thenReturn(new java.math.BigDecimal("99"));

        AiEmbeddingResult result = service.execute(7L, "request-1", request);
        assertEquals(42L, result.getPlatformId());
        assertEquals("request-1", result.getRequestId());
        assertEquals(2, result.getUsage().getInputTokens());
        assertEquals(0, new java.math.BigDecimal("1").compareTo(result.getBilling().getPointsCharged()));
        assertEquals(0, new java.math.BigDecimal("99").compareTo(result.getBilling().getPointsRemaining()));
        assertTrue(record.getResultJson().contains("embedding"));
        verify(selection).requireSettingForType("app-a", null, null, "embedding");
        verify(adapter).embed(eq(7L), eq("app-a"), eq(platform),
                argThat(params -> "hello".equals(params.get("input"))), eq("request-1"));
    }

    @Test void rejectsUnavailableModelBeforeCharging() throws Exception {
        AiModelSelectionService selection = mock(AiModelSelectionService.class);
        AiModelCatalogService catalog = mock(AiModelCatalogService.class);
        AiPointService points = mock(AiPointService.class);
        AiChatRequestRepository records = mock(AiChatRequestRepository.class);
        AiEmbeddingProviderAdapter adapter = mock(AiEmbeddingProviderAdapter.class);
        AiEmbeddingExecutionService service = new AiEmbeddingExecutionService(selection, catalog,
                Collections.singletonList(adapter), points, records, new ObjectMapper());
        AiEmbeddingRequest request = new ObjectMapper().readValue(
                "{\"appId\":\"app-a\",\"model\":\"unknown\",\"input\":\"hello\"}", AiEmbeddingRequest.class);
        when(records.findByUserIdAndAppIdAndRequestId(7L, "app-a", "request-1")).thenReturn(Optional.of(
                new AiChatRequestRecord(7L, "app-a", "embedding:key", "request-1", "hash")));
        AppAiProviderSetting setting = new AppAiProviderSetting("app-a", "acedata", 42L, true, false, false, 0L, 0L, null);
        AiProviderConfig platform = new AiProviderConfig("acedata", "ACE", null, null, "{}", "{}");
        org.springframework.test.util.ReflectionTestUtils.setField(platform, "id", 42L);
        when(selection.requireSettingForType("app-a", null, null, "embedding")).thenReturn(setting);
        when(selection.platform(setting)).thenReturn(platform);
        when(adapter.supports("acedata")).thenReturn(true);

        assertThrows(BusinessException.class, () -> service.execute(7L, "request-1", request));
        verifyNoInteractions(points);
        verify(adapter, never()).embed(any(), any(), any(), any(), any());
    }

    @Test void explicitPlatformIdRoutesSameModelToCompatibleProvider() throws Exception {
        AiModelSelectionService selection = mock(AiModelSelectionService.class);
        AiModelCatalogService catalog = mock(AiModelCatalogService.class);
        AiPointService points = mock(AiPointService.class);
        AiChatRequestRepository records = mock(AiChatRequestRepository.class);
        AiEmbeddingProviderAdapter ace = mock(AiEmbeddingProviderAdapter.class);
        AiEmbeddingProviderAdapter compatible = mock(AiEmbeddingProviderAdapter.class);
        when(ace.supports("acedata")).thenReturn(true);
        when(compatible.supports("compatible")).thenReturn(true);
        AiEmbeddingExecutionService service = new AiEmbeddingExecutionService(selection, catalog,
                java.util.Arrays.asList(ace, compatible), points, records, new ObjectMapper());
        AiEmbeddingRequest request = new ObjectMapper().readValue(
                "{\"appId\":\"app-a\",\"model\":\"embed-shared\",\"input\":\"hello\",\"platformId\":44}", AiEmbeddingRequest.class);
        when(records.findByUserIdAndAppIdAndRequestId(7L, "app-a", "request-2")).thenReturn(Optional.of(
                new AiChatRequestRecord(7L, "app-a", "embedding:key-2", "request-2", "hash")));
        AppAiProviderSetting setting = new AppAiProviderSetting("app-a", "compatible", 44L, true, false, false, 0L, 0L, null);
        AiProviderConfig platform = new AiProviderConfig("compatible", "Vendor", null, null, "{}", "{}");
        org.springframework.test.util.ReflectionTestUtils.setField(platform, "id", 44L);
        when(selection.requireSetting("app-a", null, 44L)).thenReturn(setting);
        when(selection.platform(setting)).thenReturn(platform);
        Map<String, Object> model = new HashMap<String, Object>();
        model.put("id", "embed-shared"); model.put("type", "embedding");
        model.put("provider", "compatible"); model.put("pricing", Collections.singletonMap("available", true));
        when(catalog.list("app-a", null, 44L)).thenReturn(Collections.singletonList(model));
        Map<String, Object> response = new HashMap<String, Object>();
        response.put("data", Collections.singletonList(Collections.singletonMap("embedding", Collections.singletonList(0.5))));
        response.put("usage", Collections.singletonMap("prompt_tokens", 3));
        response.put("_billing", Collections.singletonMap("pointsRemaining", 19));
        when(compatible.embed(eq(7L), eq("app-a"), eq(platform), anyMap(), eq("request-2"))).thenReturn(response);

        AiEmbeddingResult result = service.execute(7L, "request-2", request);

        assertEquals("compatible", result.getProviderCode());
        assertEquals(44L, result.getPlatformId());
        assertEquals("embed-shared", result.getModel());
        verify(compatible).embed(eq(7L), eq("app-a"), eq(platform), anyMap(), eq("request-2"));
        verify(ace, never()).embed(any(), any(), any(), any(), any());
    }
}
