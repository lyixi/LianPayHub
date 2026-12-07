package com.lianpayhub.service.ai.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

@Component
public class DeepSeekProviderAdapter extends OpenAiCompatibleProviderAdapter {
    public DeepSeekProviderAdapter(ObjectMapper mapper) { super(mapper); }
    @Override public String providerCode() { return "deepseek"; }
    @Override public boolean supports(String code) { return "deepseek".equalsIgnoreCase(code); }
}
