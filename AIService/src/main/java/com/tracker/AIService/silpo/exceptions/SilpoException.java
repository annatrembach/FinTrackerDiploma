package com.tracker.AIService.silpo.exceptions;

import lombok.Getter;

@Getter
public class SilpoException extends RuntimeException {

    public enum Code {
        NOT_CONNECTED, REAUTH_REQUIRED, AUTH_REJECTED,
        CART_NOT_READY, INVALID_STATE, RECEIPT_UNPARSEABLE, API_ERROR
    }

    private final Code code;

    private SilpoException(Code code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public static SilpoException notConnected() {
        return new SilpoException(Code.NOT_CONNECTED, "Silpo is not connected", null);
    }
    public static SilpoException reauthRequired(Throwable cause) {
        return new SilpoException(Code.REAUTH_REQUIRED, "Silpo connection must be re-authorized", cause);
    }
    public static SilpoException authRejected() {
        return new SilpoException(Code.AUTH_REJECTED, "Silpo rejected the access token", null);
    }
    public static SilpoException cartNotReady(String m) { return new SilpoException(Code.CART_NOT_READY, m, null); }
    public static SilpoException invalidState() { return new SilpoException(Code.INVALID_STATE, "Invalid or expired OAuth state", null); }
    public static SilpoException unparseable(String m) { return new SilpoException(Code.RECEIPT_UNPARSEABLE, m, null); }
    public static SilpoException apiError(String m, Throwable c) { return new SilpoException(Code.API_ERROR, m, c); }
}
