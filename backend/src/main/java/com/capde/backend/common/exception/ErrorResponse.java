package com.capde.backend.common.exception;

public record ErrorResponse(
        String code,
        String message
) {
}