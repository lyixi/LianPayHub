package com.lianpayhub.web.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class CloseAccountRequest {
    @NotBlank
    @Pattern(regexp = "[0-9]{6}")
    public String code;
}
