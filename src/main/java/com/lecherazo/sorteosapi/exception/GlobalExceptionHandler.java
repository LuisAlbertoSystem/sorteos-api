package com.lecherazo.sorteosapi.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Map;
import java.util.TreeMap;

/**
 * Convierte todas las excepciones en {@code {mensaje, campos?}} con el código HTTP del contrato.
 * Hereda de ResponseEntityExceptionHandler para que las excepciones estándar de Spring MVC
 * (método no permitido, parámetro faltante, ruta inexistente...) salgan con el mismo formato.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(DemasiadasPeticiones.class)
    public ResponseEntity<ErrorResponseDTO> demasiadasPeticiones(DemasiadasPeticiones ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getReintentarEnSegundos()))
                .body(new ErrorResponseDTO(ex.getMessage()));
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponseDTO> api(ApiException ex) {
        return ResponseEntity.status(ex.getEstado()).body(new ErrorResponseDTO(ex.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponseDTO> accesoDenegado(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ErrorResponseDTO("No tienes permiso para hacer esto"));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponseDTO> integridad(DataIntegrityViolationException ex) {
        log.warn("Violación de integridad en la base de datos: {}", ex.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorResponseDTO("La operación choca con datos que ya existen o están en uso"));
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, PessimisticLockingFailureException.class})
    public ResponseEntity<ErrorResponseDTO> bloqueo(Exception ex) {
        log.warn("Conflicto de concurrencia: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorResponseDTO("Otra operación está modificando lo mismo. Inténtalo de nuevo"));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponseDTO> tipoIncorrecto(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest().body(new ErrorResponseDTO("El valor de «" + ex.getName() + "» no es válido"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponseDTO> inesperado(Exception ex) {
        log.error("Error inesperado", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorResponseDTO("Ocurrió un error inesperado"));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        Map<String, String> campos = new TreeMap<>();
        ex.getBindingResult().getFieldErrors().forEach(e -> campos.putIfAbsent(e.getField(),
                e.getDefaultMessage() != null ? e.getDefaultMessage() : "Valor no válido"));
        ex.getBindingResult().getGlobalErrors().forEach(e -> campos.putIfAbsent(e.getObjectName(),
                e.getDefaultMessage() != null ? e.getDefaultMessage() : "Valor no válido"));
        String mensaje = campos.isEmpty() ? "Revisa los datos enviados" : campos.values().iterator().next();
        return ResponseEntity.badRequest().body(new ErrorResponseDTO(mensaje, campos));
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        return ResponseEntity.badRequest().body(new ErrorResponseDTO("El cuerpo de la petición no es válido"));
    }

    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException ex, HttpHeaders headers,
                                                                          HttpStatusCode status, WebRequest request) {
        return ResponseEntity.badRequest().body(new ErrorResponseDTO("El archivo supera el tamaño máximo permitido (5 MB)"));
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        HttpStatus status = HttpStatus.resolve(statusCode.value());
        String mensaje = switch (statusCode.value()) {
            case 404 -> "No se encontró lo que buscas";
            case 405 -> "Método no permitido";
            case 415 -> "Tipo de contenido no admitido";
            case 400 -> "La petición no es válida";
            default -> status != null ? status.getReasonPhrase() : "Error";
        };
        if (statusCode.is5xxServerError()) {
            log.error("Error del servidor ({})", statusCode.value(), ex);
            mensaje = "Ocurrió un error inesperado";
        }
        return ResponseEntity.status(statusCode).headers(headers).body(new ErrorResponseDTO(mensaje));
    }
}
