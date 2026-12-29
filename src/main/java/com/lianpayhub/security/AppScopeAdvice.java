package com.lianpayhub.security;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import java.lang.reflect.Type;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

@ControllerAdvice
public class AppScopeAdvice extends RequestBodyAdviceAdapter {
    private final HttpServletRequest request;

    public AppScopeAdvice(HttpServletRequest request) {
        this.request = request;
    }

    @Override
    public boolean supports(MethodParameter parameter, Type type, Class<? extends HttpMessageConverter<?>> converter) {
        return AppScopedRequest.class.isAssignableFrom(parameter.getParameterType());
    }

    @Override
    public Object afterBodyRead(Object body, HttpInputMessage input, MethodParameter parameter,
                                Type type, Class<? extends HttpMessageConverter<?>> converter) {
        Object appId = request.getAttribute(ApiAppAuthenticationFilter.RESOLVED_APP_ID);
        if (appId != null && !appId.equals(((AppScopedRequest) body).appId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "请求与应用身份不匹配");
        }
        return body;
    }
}
