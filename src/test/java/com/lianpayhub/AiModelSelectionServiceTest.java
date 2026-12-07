package com.lianpayhub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.domain.ai.AppAiProviderSetting;
import com.lianpayhub.domain.platform.AppPlatformPolicy;
import com.lianpayhub.domain.platform.PlatformConfigCategory;
import com.lianpayhub.domain.user.BindType;
import com.lianpayhub.domain.user.UserAppBinding;
import com.lianpayhub.repository.AiProviderConfigRepository;
import com.lianpayhub.repository.AppAiProviderSettingRepository;
import com.lianpayhub.repository.UserAppBindingRepository;
import com.lianpayhub.service.ai.AiModelCatalogService;
import com.lianpayhub.service.ai.AiModelSelection;
import com.lianpayhub.service.ai.AiModelSelectionService;
import com.lianpayhub.service.platform.AppPlatformPolicyService;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiModelSelectionServiceTest {
    private com.lianpayhub.repository.AppInfoRepository apps;
    private AppAiProviderSettingRepository settings;
    private UserAppBindingRepository bindings;
    private AiModelCatalogService catalog;
    private AppPlatformPolicyService policies;
    private AiModelSelectionService service;
    private AppAiProviderSetting primary;
    private AppAiProviderSetting secondary;
    private UserAppBinding binding;

    @BeforeEach
    void setUp() {
        settings = mock(AppAiProviderSettingRepository.class);
        AiProviderConfigRepository platforms = mock(AiProviderConfigRepository.class);
        bindings = mock(UserAppBindingRepository.class);
        catalog = mock(AiModelCatalogService.class);
        policies = mock(AppPlatformPolicyService.class);
        primary = new AppAiProviderSetting("app-a", "compatible", 10L, true, false, true, 0L, 0L, null);
        primary.setDefaultModel("gpt-main");
        secondary = new AppAiProviderSetting("app-a", "compatible", 11L, true, false, false, 0L, 0L, null);
        binding = new UserAppBinding(7L, "app-a", BindType.MOBILE_LOGIN);
        when(settings.findByAppIdOrderByIdAsc("app-a")).thenReturn(Arrays.asList(primary, secondary));
        when(bindings.findByUserIdAndAppId(7L, "app-a")).thenReturn(Optional.of(binding));
        when(platforms.findById(10L)).thenReturn(Optional.of(platform(10L)));
        when(platforms.findById(11L)).thenReturn(Optional.of(platform(11L)));
        Map<String, Object> model = new HashMap<String, Object>();
        model.put("id", "gpt-main");
        model.put("type", "chat");
        when(catalog.list("app-a", null, 11L)).thenReturn(Collections.singletonList(model));
        apps = mock(com.lianpayhub.repository.AppInfoRepository.class);
        service = new AiModelSelectionService(settings, platforms, bindings, policies, catalog, new ObjectMapper(), apps);
    }

    @Test
    void routesEachModelTypeIndependentlyAndHonorsExplicitPlatform() {
        com.lianpayhub.domain.app.AppInfo app = mock(com.lianpayhub.domain.app.AppInfo.class);
        when(apps.findByAppId("app-a")).thenReturn(Optional.of(app));
        when(app.getAiTypeDefaults()).thenReturn("{\"chat\":10,\"embedding\":11}");
        service.listModels("app-a", null, null, "chat");
        service.listModels("app-a", null, null, "embedding");
        service.listModels("app-a", null, 10L, "embedding");
        verify(catalog).platformModels(10L, "chat");
        verify(catalog).platformModels(11L, "embedding");
        verify(catalog).platformModels(10L, "embedding");
        assertSame(secondary, service.requireSettingForType("app-a", null, null, "embedding"));
    }

    @Test
    void usesAppDefaultUntilAccountChoosesPreference() {
        AiModelSelection initial = service.describe(7L, "app-a");
        assertEquals("gpt-main", initial.getDefaultModels().get("chat").getModel());
        assertEquals("gpt-main", initial.getSelectedModel());
        assertEquals(Long.valueOf(10L), initial.getPlatformId());
        AiModelSelection switchedWithoutChangingModel = service.resolveForChat(7L, "app-a", null, 11L, null);
        assertEquals("gpt-main", switchedWithoutChangingModel.getSelectedModel());
        assertEquals(Long.valueOf(11L), switchedWithoutChangingModel.getPlatformId());

        AiModelSelection preferred = service.savePreference(7L, "app-a", "gpt-main", 11L);
        assertEquals("gpt-main", preferred.getPreferredModel());
        assertEquals(Long.valueOf(11L), preferred.getPlatformId());

        AiModelSelection switched = service.resolveForChat(7L, "app-a", null, 10L, null);
        assertEquals("gpt-main", switched.getSelectedModel());
        assertEquals(Long.valueOf(10L), switched.getPlatformId());
    }

    @Test
    void rejectsProviderIdConflictAndUnknownPreferredModel() {
        assertThrows(BusinessException.class,
                () -> service.resolveForChat(7L, "app-a", "acedata", 10L, "gpt-main"));
        assertThrows(BusinessException.class,
                () -> service.savePreference(7L, "app-a", "not-listed", 11L));
    }

    @Test
    void disabledAiPolicyDoesNotAdvertisePreferredModelAsSelected() {
        binding.setPreferredAiModel("gpt-main", 11L);
        when(policies.find("app-a", PlatformConfigCategory.AI)).thenReturn(Optional.of(
                new AppPlatformPolicy("app-a", PlatformConfigCategory.AI, false, null, null, null, null)));

        AiModelSelection selection = service.describe(7L, "app-a");
        assertEquals("gpt-main", selection.getPreferredModel());
        assertNull(selection.getSelectedModel());
        assertNull(selection.getPlatformId());
    }

    private AiProviderConfig platform(Long id) {
        AiProviderConfig value = new AiProviderConfig("compatible", "Platform " + id,
                "https://example.test/v1", null, "{}", "{\"apiKey\":\"test\"}");
        ReflectionTestUtils.setField(value, "id", id);
        return value;
    }
}
