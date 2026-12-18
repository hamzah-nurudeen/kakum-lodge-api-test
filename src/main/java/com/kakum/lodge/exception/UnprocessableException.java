package com.kakum.lodge.exception;

/** The request is well-formed but can't be honoured as sent: an Idempotency-Key reused for a different request. */
public class UnprocessableException extends RuntimeException {
    public UnprocessableException(String message) { super(message); }
}
