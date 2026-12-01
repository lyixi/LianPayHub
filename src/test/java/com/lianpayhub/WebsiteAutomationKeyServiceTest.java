package com.lianpayhub;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.config.WebsiteAutomationInterceptor;
import com.lianpayhub.service.website.WebsiteAutomationKeyService;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WebsiteAutomationKeyServiceTest {
    @Test void onlyDisabledKeysCanBeDeleted() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        WebsiteAutomationKeyService service = new WebsiteAutomationKeyService(jdbc);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(1L))).thenReturn(1);
        assertThrows(BusinessException.class, () -> service.deleteDisabled(1L));
        verify(jdbc).update("DELETE FROM website_automation_key WHERE id=? AND enabled=b'0'", 1L);
        when(jdbc.update("DELETE FROM website_automation_key WHERE id=? AND enabled=b'0'", 2L)).thenReturn(1);
        assertDoesNotThrow(() -> service.deleteDisabled(2L));
    }
    @Test void refusesUnknownPermissionAndScopedNonProductPermission() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        WebsiteAutomationKeyService service = new WebsiteAutomationKeyService(jdbc);
        assertThrows(BusinessException.class, () -> service.create("agent", Arrays.asList("admin.users"), null, null));
        assertThrows(BusinessException.class, () -> service.create("agent", Arrays.asList("products.read", "articles.update"), Arrays.asList("app-one"), null));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test void storesOnlyHashAndExposesKeyOnce() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenReturn(Collections.singletonMap("id", 1L));
        WebsiteAutomationKeyService service = new WebsiteAutomationKeyService(jdbc);
        Map<String, Object> created = service.create("release agent", Arrays.asList("products.read", "media.upload"), Arrays.asList("app-one"), null);
        String secret = (String) created.get("key");
        assertTrue(secret.matches("wsa_[A-Za-z0-9_-]{43}"));
        ArgumentCaptor<Object> values = ArgumentCaptor.forClass(Object.class);
        verify(jdbc).update(startsWith("INSERT INTO website_automation_key"), values.capture(), values.capture(), values.capture(),
                values.capture(), values.capture(), values.capture(), values.capture(), values.capture());
        assertEquals(secret.substring(0, 16), values.getAllValues().get(1));
        assertNotEquals(secret, values.getAllValues().get(2));
        assertEquals(64, String.valueOf(values.getAllValues().get(2)).length());
    }

    @Test void mapsEveryResourceActionToItsOwnPermission() {
        assertEquals("products.read", WebsiteAutomationInterceptor.permission("GET", "/automation/website/products/demo"));
        assertEquals("products.create", WebsiteAutomationInterceptor.permission("POST", "/automation/website/products"));
        assertEquals("products.update", WebsiteAutomationInterceptor.permission("PATCH", "/automation/website/products/demo"));
        assertEquals("products.delete", WebsiteAutomationInterceptor.permission("DELETE", "/automation/website/products/demo"));
        assertEquals("products.publish", WebsiteAutomationInterceptor.permission("PATCH", "/automation/website/products/demo/status"));
        assertEquals("media.delete", WebsiteAutomationInterceptor.permission("DELETE", "/automation/website/media/12"));
        assertNull(WebsiteAutomationInterceptor.permission("POST", "/automation/website/products/demo/status"));
        assertNull(WebsiteAutomationInterceptor.permission("GET", "/automation/website/unknown"));
    }
}
