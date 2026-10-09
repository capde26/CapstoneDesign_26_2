package com.capde.backend.photo;

import org.springframework.http.HttpStatus;

public class PhotoAccessException extends RuntimeException{

    private final HttpStatus status;

    public PhotoAccessException(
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
