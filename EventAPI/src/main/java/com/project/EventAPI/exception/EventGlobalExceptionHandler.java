package com.project.EventAPI.exception;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class EventGlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(EventGlobalExceptionHandler.class);

  @ExceptionHandler(EventNotFoundException.class)
  public ResponseEntity<ErrorResponse> handleEventNotFound(EventNotFoundException e) {
    ErrorResponse erro = new ErrorResponse(e.getMessage(), HttpStatus.NOT_FOUND.value());
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(erro);
  }

  @ExceptionHandler(ResourceNotFoundException.class)
  public ResponseEntity<ErrorResponse> handleResourceNotFound(ResourceNotFoundException e) {
    ErrorResponse erro = new ErrorResponse(e.getMessage(), HttpStatus.NOT_FOUND.value());
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(erro);
  }

  @Override
  protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body,
      HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    if (ex instanceof MethodArgumentNotValidException validation) {
      Map<String, String> erros = new HashMap<>();
      validation.getBindingResult().getFieldErrors()
          .forEach(error -> erros.put(error.getField(), error.getDefaultMessage()));
      body = new ValidationErrorResponse(erros);
    } else {
      String message = status.is4xxClientError() ? "Requisição inválida." : "Erro interno no servidor.";
      body = new ErrorResponse(message, status.value());
    }
    return super.handleExceptionInternal(ex, body, headers, status, request);
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException e) {
    ErrorResponse erro = new ErrorResponse("Argumento inválido.", HttpStatus.BAD_REQUEST.value());
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(erro);
  }

  @ExceptionHandler(DateEventInvalidException.class)
  public ResponseEntity<ErrorResponse> handleDateEventInvalid(DateEventInvalidException e) {
    ErrorResponse erro = new ErrorResponse(e.getMessage(), HttpStatus.BAD_REQUEST.value());
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(erro);
  }

  @ExceptionHandler({EventHasDependenciesException.class, ObjectOptimisticLockingFailureException.class})
  public ResponseEntity<ErrorResponse> handleConflict(RuntimeException e) {
    String message = e instanceof EventHasDependenciesException
        ? e.getMessage()
        : "O recurso foi alterado por outra requisição. Recarregue os dados e tente novamente.";
    ErrorResponse erro = new ErrorResponse(message, HttpStatus.CONFLICT.value());
    return ResponseEntity.status(HttpStatus.CONFLICT).body(erro);
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(DataIntegrityViolationException e) {
    ErrorResponse erro = new ErrorResponse("Violação de integridade de dados. Verifique campos únicos ou obrigatórios.",
        HttpStatus.CONFLICT.value());
    return ResponseEntity.status(HttpStatus.CONFLICT).body(erro);
  }

  @ExceptionHandler(org.springframework.security.core.AuthenticationException.class)
  public ResponseEntity<ErrorResponse> unauthorized() {
    return ResponseEntity.status(401).body(new ErrorResponse("Credenciais inválidas.", 401));
  }

  @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
  public ResponseEntity<ErrorResponse> forbidden() {
    return ResponseEntity.status(403).body(new ErrorResponse("Acesso negado.", 403));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ErrorResponse> handleGenericException(Exception e) {
    log.error("Unhandled exception: {} at {}", e.getClass().getName(), Arrays.toString(e.getStackTrace()));
    ErrorResponse erro = new ErrorResponse("Erro interno no servidor.", HttpStatus.INTERNAL_SERVER_ERROR.value());
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(erro);
  }
}
