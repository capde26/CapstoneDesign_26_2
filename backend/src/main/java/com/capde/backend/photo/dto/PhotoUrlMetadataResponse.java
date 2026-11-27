package com.capde.backend.photo.dto;

public record PhotoUrlMetadataResponse(
    String experiment,
    int httpStatus,
    Object result
){
    
}