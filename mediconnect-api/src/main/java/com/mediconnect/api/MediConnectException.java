package com.mediconnect.api;

/** The only exception that service methods throw on purpose. The message is safe to show to the user. */
public class MediConnectException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ErrorCode code;

    public MediConnectException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode getCode() {
        return code;
    }
}
