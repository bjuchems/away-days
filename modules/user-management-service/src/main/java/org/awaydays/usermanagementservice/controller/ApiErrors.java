package org.awaydays.usermanagementservice.controller;

import feign.FeignException;

import lombok.extern.slf4j.Slf4j;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Slf4j
public class ApiErrors {
    @ExceptionHandler({
        org.springframework.web.bind.MethodArgumentNotValidException.class,
        org.springframework.http.converter.HttpMessageNotReadableException.class
    })
    public ResponseEntity<Void> invalidRequest() {
        log.info("Invalid management request");
        return ResponseEntity.badRequest().build();
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Void> conflict() {
        log.info("Operation rejected by a data constraint");
        return ResponseEntity.status(HttpStatus.CONFLICT).build();
    }

    @ExceptionHandler(FeignException.class)
    public ResponseEntity<Void> upstream(FeignException error) {
        log.info("Identity operation failed with status {}", error.status());
        HttpStatus status =
                switch (error.status()) {
                    case 400 -> HttpStatus.BAD_REQUEST;
                    case 409 -> HttpStatus.CONFLICT;
                    default -> HttpStatus.BAD_GATEWAY;
                };
        return ResponseEntity.status(status).build();
    }
}
