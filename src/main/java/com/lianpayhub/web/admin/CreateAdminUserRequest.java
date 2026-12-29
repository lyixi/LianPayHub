package com.lianpayhub.web.admin;

import com.lianpayhub.domain.admin.AdminRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CreateAdminUserRequest {
    @NotBlank
    private String username;
    @NotBlank
    @Size(min = 8, max = 64)
    private String password;
    private String displayName;
    private AdminRole role;
    private java.util.Set<String> permissions;
    public java.util.Set<String> permissions() { return permissions; }

    public AdminRole role() { return role; }

    public String username() { return username; }
    public String password() { return password; }
    public String displayName() { return displayName; }
}
