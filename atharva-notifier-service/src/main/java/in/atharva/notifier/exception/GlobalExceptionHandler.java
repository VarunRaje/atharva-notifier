package in.atharva.notifier.exception;

import in.atharva.notifier.model.ApiError;
import in.atharva.notifier.model.FailedResult;
import in.atharva.notifier.model.ValidationError;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.stream.Collectors;

/** Turns exceptions into the error responses described in openapi.yaml. */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** Our own checks (service layer). */
    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ValidationError> invalidRequest(InvalidRequestException e) {
        return badRequest(e.getMessage());
    }

    /** Request body fails the spec's rules, e.g. a missing "name". */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ValidationError> invalidBody(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::describe)
                .sorted()
                .collect(Collectors.joining("; "));
        return badRequest(message.isEmpty() ? "invalid request body" : message);
    }

    /** A query parameter fails the spec's rules, e.g. email=not-an-email. */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ValidationError> invalidParameter(HandlerMethodValidationException e) {
        String message = e.getParameterValidationResults().stream()
                .map(result -> result.getMethodParameter().getParameterName() + " "
                        + result.getResolvableErrors().getFirst().getDefaultMessage())
                .collect(Collectors.joining("; "));
        return badRequest(message.isEmpty() ? "invalid request" : message);
    }

    /** Same, when checked by @Validated on the generated API (e.g. sendWishToSubscriber.email). */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ValidationError> constraintViolation(ConstraintViolationException e) {
        String message = e.getConstraintViolations().stream()
                .map(v -> {
                    String path = v.getPropertyPath().toString();
                    return path.substring(path.lastIndexOf('.') + 1) + " " + v.getMessage();
                })
                .sorted()
                .collect(Collectors.joining("; "));
        return badRequest(message.isEmpty() ? "invalid request" : message);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ValidationError> missingParameter(MissingServletRequestParameterException e) {
        return badRequest(e.getParameterName() + " is required");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ValidationError> wrongType(MethodArgumentTypeMismatchException e) {
        return badRequest(e.getName() + " has an invalid value: " + e.getValue());
    }

    /** No body, or not valid JSON. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ValidationError> unreadableBody(HttpMessageNotReadableException e) {
        // Valid JSON but a field of the wrong type or format, e.g. birthday "20-12-1985":
        // name the field instead of rejecting the whole body
        String field = invalidField(e);
        if (field != null) {
            return badRequest(field + " has an invalid value");
        }
        return badRequest("request body is missing or is not valid JSON");
    }

    /** The JSON field Jackson couldn't read (e.g. "birthday", "lists[0]"), or null. */
    private static String invalidField(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof JacksonException jackson && !jackson.getPath().isEmpty()) {
                StringBuilder field = new StringBuilder();
                for (JacksonException.Reference ref : jackson.getPath()) {
                    if (ref.getPropertyName() != null) {
                        field.append(field.isEmpty() ? "" : ".").append(ref.getPropertyName());
                    } else if (ref.getIndex() >= 0) {
                        field.append('[').append(ref.getIndex()).append(']');
                    }
                }
                return field.isEmpty() ? null : field.toString();
            }
            if (cause.getCause() == cause) {
                break;
            }
        }
        return null;
    }

    /** listmonk refused the send: pass on its status and reason. */
    @ExceptionHandler(WishDeliveryException.class)
    public ResponseEntity<FailedResult> deliveryFailed(WishDeliveryException e) {
        return ResponseEntity.status(e.getStatus())
                .body(new FailedResult(FailedResult.StatusEnum.FAILED, e.getEmail(), e.getListmonkResponse()));
    }

    /** listmonk refused a subscriber request: pass on its status and reason. */
    @ExceptionHandler(ListmonkRequestException.class)
    public ResponseEntity<ApiError> listmonkRefused(ListmonkRequestException e) {
        return ResponseEntity.status(e.getStatus()).body(new ApiError(e.getReason()));
    }

    private static ResponseEntity<ValidationError> badRequest(String message) {
        log.info("Rejected request: {}", message);
        return ResponseEntity.badRequest().body(new ValidationError(message));
    }

    private static String describe(FieldError error) {
        return error.getField() + " " + error.getDefaultMessage();
    }
}
