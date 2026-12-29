package com.lianpayhub.security;

import com.lianpayhub.config.SecurityProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

@Component
public class ClientIpResolver {
    private final SecurityProperties securityProperties;

    public ClientIpResolver(SecurityProperties securityProperties) {
        this.securityProperties = securityProperties;
    }

    public String resolve(HttpServletRequest request) {
        String peer = request.getRemoteAddr();
        if (peer == null || !securityProperties.getTrustedProxyIps().contains(peer)) return peer;
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded == null || forwarded.length() > 512) return peer;
        String[] hops = forwarded.split(",");
        for (int index = hops.length - 1; index >= 0; index--) {
            String hop = hops[index].trim();
            if (!isIpLiteral(hop)) return peer;
            if (!securityProperties.getTrustedProxyIps().contains(hop)) return hop;
        }
        return peer;
    }

    private boolean isIpLiteral(String value) {
        if (value.isEmpty() || value.length() > 45) return false;
        if (value.indexOf(':') >= 0) return value.matches("[0-9a-fA-F:.%]+");
        if (!value.matches("[0-9.]+")) return false;
        String[] parts = value.split("\\.", -1);
        if (parts.length != 4) return false;
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 3 || Integer.parseInt(part) > 255) return false;
        }
        return true;
    }
}
