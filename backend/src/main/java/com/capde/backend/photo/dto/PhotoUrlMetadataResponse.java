package com.capde.backend.photo.dto;

public record PhotoUrlMetadataResponse(
    String experiment,
    String metadataType,
    int httpStatus,
    Object result
){
    
}