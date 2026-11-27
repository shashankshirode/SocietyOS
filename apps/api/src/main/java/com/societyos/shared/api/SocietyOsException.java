package com.societyos.shared.api;

import org.springframework.http.HttpStatus;

public class SocietyOsException extends RuntimeException {

    private final String code;
    private final HttpStatus httpStatus;

    public SocietyOsException(String code, String message, HttpStatus httpStatus) {
        super(message);
        this.code = code;
        this.httpStatus = httpStatus;
    }

    public static SocietyOsException notFound(String message) {
        return new SocietyOsException("NOT_FOUND", message, HttpStatus.NOT_FOUND);
    }

    public static SocietyOsException conflict(String message) {
        return new SocietyOsException("CONFLICT", message, HttpStatus.CONFLICT);
    }

    public static SocietyOsException badRequest(String code, String message) {
        return new SocietyOsException(code, message, HttpStatus.BAD_REQUEST);
    }

    public static SocietyOsException forbidden(String message) {
        return new SocietyOsException("FORBIDDEN", message, HttpStatus.FORBIDDEN);
    }

    public String getCode() { return code; }
    public HttpStatus getHttpStatus() { return httpStatus; }
}
