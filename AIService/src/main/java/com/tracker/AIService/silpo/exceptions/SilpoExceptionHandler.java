package com.tracker.AIService.silpo.exceptions;

import com.tracker.AIService.silpo.controllers.SilpoController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = SilpoController.class)
public class SilpoExceptionHandler {

    @ExceptionHandler(SilpoException.class)
    public ProblemDetail handle(SilpoException e) {
        HttpStatus status = switch (e.getCode()) {
            case NOT_CONNECTED, REAUTH_REQUIRED -> HttpStatus.CONFLICT;
            case CART_NOT_READY, RECEIPT_UNPARSEABLE -> HttpStatus.UNPROCESSABLE_ENTITY;
            case INVALID_STATE -> HttpStatus.BAD_REQUEST;
            default -> HttpStatus.BAD_GATEWAY;
        };
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, e.getMessage());
        pd.setProperty("code", "SILPO_" + e.getCode().name());
        return pd;
    }
}
