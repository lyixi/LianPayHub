package com.lianpayhub.web.admin;

import com.lianpayhub.domain.packageinfo.PackageStatus;
import jakarta.validation.constraints.NotNull;

public class ChangePackageStatusRequest {
    @NotNull
    private PackageStatus status;

    public PackageStatus status() { return status; }
}
