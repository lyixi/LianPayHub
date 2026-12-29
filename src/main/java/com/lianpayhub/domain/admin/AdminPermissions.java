package com.lianpayhub.domain.admin;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import java.util.*;

/** Stable module names are shared by the API, console and clipboard format. */
public final class AdminPermissions {
    private AdminPermissions() {}

    public static final Set<String> WEBSITE = Set.of("products", "articles", "pages", "media", "leads",
            "redirects", "automation", "site", "content");
    public static final Set<String> BACKEND = Set.of("dashboard", "apps", "commerce", "channels", "users",
            "members", "bindings", "devices", "callbacks", "launches", "adapter", "logs", "tools");
    private static final Set<String> ACTIONS = Set.of("create", "delete", "update", "read");

    public static Set<String> all(AdminRole role) {
        Set<String> result = new TreeSet<>();
        if (role == null) return result;
        if (role != AdminRole.WEBSITE_ADMIN) add(result, BACKEND);
        if (role != AdminRole.BACKEND_ADMIN) add(result, WEBSITE);
        return result;
    }

    private static void add(Set<String> result, Set<String> modules) {
        for (String module : modules) {
            Set<String> actions = switch (module) {
                case "dashboard", "callbacks", "launches", "logs", "tools" -> Set.of("read");
                case "site", "content", "leads", "adapter" -> Set.of("read", "update");
                case "bindings", "users" -> Set.of("read", "create", "update");
                case "devices" -> Set.of("read", "update", "delete");
                default -> ACTIONS;
            };
            for (String action : actions) result.add(module + "." + action);
        }
    }

    public static String encode(AdminRole role, Set<String> grants) {
        if (grants == null) return "";
        if (grants.stream().anyMatch(Objects::isNull) || !all(role).containsAll(grants)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "权限与管理员身份不匹配");
        }
        return String.join(",", new TreeSet<>(grants));
    }

    public static Set<String> decode(AdminRole role, String stored) {
        if (role == AdminRole.SUPER_ADMIN || stored == null) return all(role);
        if (stored.isEmpty()) return Set.of();
        Set<String> grants = new TreeSet<>(Arrays.asList(stored.split(",")));
        grants.retainAll(all(role));
        return grants;
    }
}
