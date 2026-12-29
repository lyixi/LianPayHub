package com.lianpayhub.web.admin;

import com.lianpayhub.domain.admin.AdminRole;

public record AdminProfileResult(Long adminId, String username, String displayName, AdminRole role,
                                 boolean defaultPasswordWarning, java.util.Set<String> permissions) {}
