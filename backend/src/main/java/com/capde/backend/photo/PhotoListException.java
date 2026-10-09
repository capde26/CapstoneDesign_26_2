package com.capde.backend.photo;

import org.springframework.http.HttpStatus;

public class PhotoListException extends RuntimeException {

    private final HttpStatus status;

    public PhotoListException(
            HttpStatus status,
            String message
    ) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}