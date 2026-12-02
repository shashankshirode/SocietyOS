package com.societyos.shared.api;

import com.societyos.shared.domain.ErrorCode;
import org.springframework.http.HttpStatus;

import java.io.Serial;

public class SocietyOsException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String code;
    private final HttpStatus httpStatus;

    public SocietyOsException(String code, String message, HttpStatus httpStatus) {
        super(message);
        this.code = code;
        this.httpStatus = httpStatus;
    }

    public SocietyOsException(ErrorCode errorCode, String message) {
        this(errorCode.name(), message, errorCode.defaultStatus());
    }

    public static SocietyOsException of(ErrorCode errorCode, String message) {
        return new SocietyOsException(errorCode, message);
    }

    public static SocietyOsException of(ErrorCode errorCode, String message, HttpStatus status) {
        return new SocietyOsException(errorCode.name(), message, status);
    }

    public static SocietyOsException notFound(String message) {
        return of(ErrorCode.NOT_FOUND, message);
    }

    public static SocietyOsException conflict(String message) {
        return of(ErrorCode.CONFLICT, message);
    }

    public static SocietyOsException badRequest(String code, String message) {
        return new SocietyOsException(code, message, HttpStatus.BAD_REQUEST);
    }

    public static SocietyOsException forbidden(String message) {
        return of(ErrorCode.FORBIDDEN, message);
    }

    public String getCode() { return code; }
    public HttpStatus getHttpStatus() { return httpStatus; }
}
