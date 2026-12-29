package com.lianpayhub;

import com.lianpayhub.config.SecurityProperties;
import com.lianpayhub.security.ClientIpResolver;
import com.lianpayhub.security.AdminIpWhitelistFilter;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ClientIpResolverTest {
    @Test
    public void ignoresForwardedHeadersFromUntrustedPeers() {
        SecurityProperties properties = new SecurityProperties();
        ClientIpResolver resolver = new ClientIpResolver(properties);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.5");
        request.addHeader("X-Forwarded-For", "203.0.113.7");
        request.addHeader("X-Real-IP", "203.0.113.8");
        assertEquals("198.51.100.5", resolver.resolve(request));
    }

    @Test
    public void usesClosestUntrustedHopBehindConfiguredProxy() {
        SecurityProperties properties = new SecurityProperties();
        properties.setTrustedProxyIps(Arrays.asList("127.0.0.1", "10.0.0.2"));
        ClientIpResolver resolver = new ClientIpResolver(properties);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.9, 198.51.100.5, 10.0.0.2");
        assertEquals("198.51.100.5", resolver.resolve(request));
    }

    @Test
    public void spoofedForwardedAddressCannotPassAdminWhitelist() throws Exception {
        SecurityProperties properties = new SecurityProperties();
        properties.setAdminIpWhitelist(Arrays.asList("203.0.113.7"));
        AdminIpWhitelistFilter filter = new AdminIpWhitelistFilter(properties, new ClientIpResolver(properties));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/api/users");
        request.setRemoteAddr("198.51.100.5");
        request.addHeader("X-Forwarded-For", "203.0.113.7");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        assertEquals(403, response.getStatus());
    }
}
