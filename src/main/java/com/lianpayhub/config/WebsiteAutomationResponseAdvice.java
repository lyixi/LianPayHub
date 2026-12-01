package com.lianpayhub.config;

import com.lianpayhub.common.api.ApiResponse;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@ControllerAdvice
public class WebsiteAutomationResponseAdvice implements ResponseBodyAdvice<Object> {
    @Override public boolean supports(MethodParameter returnType, Class converterType) { return true; }
    @Override public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
            Class selectedConverterType, ServerHttpRequest request, ServerHttpResponse response) {
        if (!(request instanceof ServletServerHttpRequest) || !request.getURI().getPath().startsWith("/automation/website/")
                || !(body instanceof ApiResponse)) return body;
        int code = ((ApiResponse<?>) body).getCode();
        if (code != 0) ((ServletServerHttpRequest) request).getServletRequest().setAttribute("websiteAutomationBusinessCode", code);
        if (code != 0) response.setStatusCode(code == 1401 ? HttpStatus.UNAUTHORIZED
                : code == 400 ? HttpStatus.BAD_REQUEST : code == 403 ? HttpStatus.FORBIDDEN
                : code == 404 ? HttpStatus.NOT_FOUND : code == 409 ? HttpStatus.CONFLICT
                : code == 429 ? HttpStatus.TOO_MANY_REQUESTS : HttpStatus.INTERNAL_SERVER_ERROR);
        return body;
    }
}
