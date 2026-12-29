package com.lianpayhub.security;

import com.lianpayhub.domain.admin.AdminPermissions;
import com.lianpayhub.domain.admin.AdminRole;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.lianpayhub.security.AdminPermissionInterceptor.allowed;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdminPermissionInterceptorTest {
    private final AdminPrincipal owner = principal(AdminRole.SUPER_ADMIN, Set.of());
    private final AdminPrincipal editor = principal(AdminRole.WEBSITE_ADMIN, Set.of("products.read", "automation.create"));

    private static AdminPrincipal principal(AdminRole role, Set<String> permissions) {
        return new AdminPrincipal(1L, "test", role, permissions);
    }

    private static AdminAccess rule(String name) throws NoSuchMethodException {
        return AdminPermissionInterceptorTest.class.getDeclaredMethod(name).getAnnotation(AdminAccess.class);
    }

    @AdminAccess void empty() {}
    @AdminAccess("unknown.read") void typo() {}
    @AdminAccess("products.read") void products() {}
    @AdminAccess({"products.read", "automation.read"}) void both() {}
    @AdminAccess(value = "automation.create", fullWebsite = true) void issue() {}
    @AdminAccess(scope = AdminAccess.Scope.SELF) void self() {}
    @AdminAccess(scope = AdminAccess.Scope.SUPER_ADMIN) void privileged() {}

    @Test
    void invalidPolicyIsDeniedEvenForOwner() throws Exception {
        assertFalse(allowed(owner, null));
        assertFalse(allowed(owner, rule("empty")));
        assertFalse(allowed(owner, rule("typo")));
    }

    @Test
    void roleAndAllRequiredGrantsAreChecked() throws Exception {
        assertFalse(allowed(null, rule("self")));
        assertTrue(allowed(editor, rule("self")));
        assertFalse(allowed(editor, rule("privileged")));
        assertTrue(allowed(owner, rule("privileged")));
        assertTrue(allowed(editor, rule("products")));
        assertFalse(allowed(principal(AdminRole.BACKEND_ADMIN, editor.getPermissions()), rule("products")));
        assertFalse(allowed(editor, rule("both")));
        assertFalse(allowed(editor, rule("issue")));
        var full = principal(AdminRole.WEBSITE_ADMIN, AdminPermissions.all(AdminRole.WEBSITE_ADMIN));
        assertTrue(allowed(full, rule("both")));
        assertTrue(allowed(full, rule("issue")));
    }
}
