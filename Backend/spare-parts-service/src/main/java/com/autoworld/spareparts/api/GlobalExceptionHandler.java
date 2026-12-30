package com.autoworld.spareparts.api;

import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail body = exception.getBody();
        body.setDetail("Le corps de la requête contient des champs invalides.");
        body.setProperty("erreurs", exception.getBindingResult().getFieldErrors().stream()
                .map(error -> Map.of("champ", error.getField(), "message",
                        error.getDefaultMessage() == null ? "Valeur invalide" : error.getDefaultMessage()))
                .toList());
        return handleExceptionInternal(exception, body, headers, status, request);
    }
}
