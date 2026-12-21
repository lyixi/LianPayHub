package com.lianpayhub.web.api;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;

public class CloseAccountRequest {
    @NotBlank
    @Pattern(regexp = "[0-9]{6}")
    public String code;
}
