package com.lianpayhub.web.admin;

import com.lianpayhub.domain.admin.AdminRole;
import jakarta.validation.constraints.NotBlank;

public class UpdateAdminUserRequest {
    private String username;
    public String username() { return username; }

    @NotBlank
    private String displayName;
    private AdminRole role;
    private java.util.Set<String> permissions;
    public java.util.Set<String> permissions() { return permissions; }

    public AdminRole role() { return role; }

    public String displayName() { return displayName; }
}
