package com.capde.backend.common.exception;

import com.capde.backend.photo.PhotoUploadException;
import com.capde.backend.photo.PhotoListException;
import com.capde.backend.photo.PhotoAccessException;
import com.capde.backend.photo.PhotoUploadCompleteException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.converter.HttpMessageNotReadableException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

        @ExceptionHandler(HttpMessageNotReadableException.class)
        public ResponseEntity<ErrorResponse> handleHttpMessageNotReadableException(
                        HttpMessageNotReadableException e) {
                ErrorResponse response = new ErrorResponse(null, "요청 형식이 올바르지 않습니다.");

                return ResponseEntity
                                .status(HttpStatus.BAD_REQUEST)
                                .body(response);
        }

        @ExceptionHandler(PhotoUploadException.class)
        public ResponseEntity<ErrorResponse> handlePhotoUploadException(
                        PhotoUploadException e) {
                ErrorResponse response = new ErrorResponse(
                                e.getCode(),
                                e.getMessage());

                return ResponseEntity
                                .status(e.getStatus())
                                .body(response);
        }

        @ExceptionHandler(PhotoListException.class)
        public ResponseEntity<ErrorResponse> handlePhotoListException(
                        PhotoListException e) {
                ErrorResponse response = new ErrorResponse(
                                null,
                                e.getMessage());

                return ResponseEntity
                                .status(e.getStatus())
                                .body(response);
        }

        @ExceptionHandler(NoResourceFoundException.class)
        public ResponseEntity<ErrorResponse> handleNoResourceFoundException(
                        NoResourceFoundException e) {
                ErrorResponse response = new ErrorResponse(
                                null,
                                "요청한 경로를 찾을 수 없습니다.");

                return ResponseEntity
                                .status(HttpStatus.NOT_FOUND)
                                .body(response);
        }

        @ExceptionHandler(Exception.class)
        public ResponseEntity<ErrorResponse> handleException(Exception e) {

                // Exception messages/cause chains can contain signed URLs or credentials.
                log.error(
                                "event=unhandled_exception type={} requestId={}",
                                e.getClass().getName(),
                                MDC.get("requestId"));

                ErrorResponse response = new ErrorResponse(
                                null,
                                "서버 내부 오류가 발생했습니다.");

                return ResponseEntity
                                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                                .body(response);
        }

        @ExceptionHandler(PhotoAccessException.class)
        public ResponseEntity<ErrorResponse> handlePhotoAccessException(
                        PhotoAccessException e) {
                ErrorResponse response = new ErrorResponse(
                                null,
                                e.getMessage());

                return ResponseEntity
                                .status(e.getStatus())
                                .body(response);
        }

        @ExceptionHandler(PhotoUploadCompleteException.class)
        public ResponseEntity<ErrorResponse> handlePhotoUploadCompleteException(
                        PhotoUploadCompleteException e) {
                ErrorResponse response = new ErrorResponse(
                                e.getCode(),
                                e.getMessage());

                return ResponseEntity
                                .status(e.getStatus())
                                .body(response);
        }

        private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

}