package com.lianpayhub.common.error;

import com.lianpayhub.common.api.ApiResponse;
import com.lianpayhub.service.ai.AiChatOutputException;
import java.util.LinkedHashMap;
import java.util.Map;
import jakarta.validation.ConstraintViolationException;
import org.springframework.validation.FieldError;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.accept.HeaderContentNegotiationStrategy;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;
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

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class, MissingServletRequestPartException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleInvalidInput() {
        // Conversion errors can contain submitted values, including credentials.
        return ApiResponse.error(ErrorCode.BAD_REQUEST.code(), ErrorCode.BAD_REQUEST.message());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiResponse<Void> handleMissingResource(NativeWebRequest request) {
        try {
            for (MediaType type : new HeaderContentNegotiationStrategy().resolveMediaTypes(request)) {
                if (type.getQualityValue() > 0 && type.isCompatibleWith(MediaType.APPLICATION_JSON)) {
                    return ApiResponse.error(ErrorCode.NOT_FOUND.code(), ErrorCode.NOT_FOUND.message());
                }
            }
        } catch (HttpMediaTypeNotAcceptableException ignored) {
            // A malformed Accept header must not cause a second failure while writing the 404.
        }
        return null;
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    @ResponseStatus(HttpStatus.NOT_ACCEPTABLE)
    public void handleNotAcceptable() {
        // No representation matches the request, including the usual JSON error body.
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleUnexpectedException(Exception ex) {
        log.error("Unhandled request exception", ex);
        return ApiResponse.error(ErrorCode.SERVER_ERROR.code(), ErrorCode.SERVER_ERROR.message());
    }
}
