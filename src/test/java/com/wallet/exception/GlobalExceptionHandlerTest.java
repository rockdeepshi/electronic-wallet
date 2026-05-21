package com.wallet.exception;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import com.wallet.dto.ErrorResponse;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

@Epic("Electronic Wallet")
@Feature("Error Handling")
@Tag("unit")
@DisplayName("全局异常处理器单元测试")
class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler handler;

    @BeforeEach
    void setUp() {
        handler = new GlobalExceptionHandler();
    }

    @Test
    @Story("ResourceNotFoundException")
    @DisplayName("资源不存在异常应返回 404")
    void handleResourceNotFound() {
        ResponseEntity<ErrorResponse> response = handler.handleResourceNotFound(
                new ResourceNotFoundException("Account not found"));

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(HttpStatus.NOT_FOUND.value(), response.getBody().getStatus());
        assertEquals("Account not found", response.getBody().getMessage());
    }

    @Test
    @Story("InvalidOperationException")
    @DisplayName("非法操作异常应返回 400")
    void handleInvalidOperation() {
        ResponseEntity<ErrorResponse> response = handler.handleInvalidOperation(
                new InvalidOperationException("Cannot transfer to self"));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(HttpStatus.BAD_REQUEST.value(), response.getBody().getStatus());
    }

    @Test
    @Story("AuthenticationException")
    @DisplayName("认证异常应返回 401")
    void handleAuthentication() {
        ResponseEntity<ErrorResponse> response = handler.handleAuthentication(
                new AuthenticationException("Bad credentials"));

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getBody().getStatus());
    }

    @Test
    @Story("InsufficientBalanceException")
    @DisplayName("余额不足异常应返回 400")
    void handleInsufficientBalance() {
        ResponseEntity<ErrorResponse> response = handler.handleInsufficientBalance(
                new InsufficientBalanceException("Not enough funds"));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(HttpStatus.BAD_REQUEST.value(), response.getBody().getStatus());
    }

    @Test
    @Story("AccessDeniedException")
    @DisplayName("访问拒绝异常应返回 403")
    void handleAccessDenied() {
        ResponseEntity<ErrorResponse> response = handler.handleAccessDenied(new AccessDeniedException("forbidden"));

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(HttpStatus.FORBIDDEN.value(), response.getBody().getStatus());
        assertEquals("Access denied", response.getBody().getMessage());
    }

    @Test
    @Story("MethodArgumentNotValidException")
    @DisplayName("请求体校验失败应返回 400 并拼接字段错误消息")
    void handleValidation() {
        MethodArgumentNotValidException ex = mock(MethodArgumentNotValidException.class);
        BindingResult bindingResult = mock(BindingResult.class);
        given(ex.getBindingResult()).willReturn(bindingResult);
        given(bindingResult.getFieldErrors()).willReturn(List.of(
                new FieldError("request", "amount", "must be positive"),
                new FieldError("request", "toAccountId", "must not be null")
        ));

        ResponseEntity<ErrorResponse> response = handler.handleValidation(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().getMessage().contains("must be positive"));
        assertTrue(response.getBody().getMessage().contains("must not be null"));
    }

    @Test
    @Story("ConstraintViolationException")
    @DisplayName("约束违反异常应返回 400 并拼接约束消息")
    void handleConstraintViolation() {
        @SuppressWarnings("unchecked")
        ConstraintViolation<Object> violation = mock(ConstraintViolation.class);
        given(violation.getMessage()).willReturn("must be a positive number");

        ConstraintViolationException ex = new ConstraintViolationException(Set.of(violation));

        ResponseEntity<ErrorResponse> response = handler.handleConstraintViolation(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("must be a positive number", response.getBody().getMessage());
    }

    @Test
    @Story("Fallback handler")
    @DisplayName("未预期的异常应返回 500")
    void handleGeneral() {
        ResponseEntity<ErrorResponse> response = handler.handleGeneral(
                new RuntimeException("something broke"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR.value(), response.getBody().getStatus());
        assertTrue(response.getBody().getMessage().contains("something broke"));
    }
}
