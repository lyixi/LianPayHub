package com.lianpayhub.common.error;

import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.service.ai.AiChatOutputException;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.validation.ConstraintViolationException;
import org.springframework.validation.FieldError;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(AiChatOutputException.class)
    @ResponseStatus(HttpStatus.OK)
    public ApiResponse<Map<String, String>> handleAiChatOutputException(AiChatOutputException ex) {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("requestId", ex.getRequestId());
        data.put("reason", ex.getReason().name());
        return new ApiResponse<>(ex.errorCode().code(), ex.getMessage(), data);
    }

    @ExceptionHandler(BusinessException.class)
    @ResponseStatus(HttpStatus.OK)
    public ApiResponse<Void> handleBusinessException(BusinessException ex) {
        return ApiResponse.error(ex.errorCode().code(), ex.getMessage());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, ConstraintViolationException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleValidationException(Exception ex) {
        if (ex instanceof MethodArgumentNotValidException) {
            MethodArgumentNotValidException validException = (MethodArgumentNotValidException) ex;
            FieldError fieldError = validException.getBindingResult().getFieldError();
            if (fieldError != null) {
                return ApiResponse.error(ErrorCode.BAD_REQUEST.code(),
                        fieldError.getField() + ": " + fieldError.getDefaultMessage());
            }
        }
        return ApiResponse.error(ErrorCode.BAD_REQUEST.code(), ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleUnexpectedException(Exception ex) {
        log.error("Unhandled request exception", ex);
        return ApiResponse.error(ErrorCode.SERVER_ERROR.code(), ErrorCode.SERVER_ERROR.message());
    }
}
