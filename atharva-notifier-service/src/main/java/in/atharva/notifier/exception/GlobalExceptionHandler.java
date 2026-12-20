package in.atharva.notifier.exception;

import in.atharva.notifier.model.FailedResult;
import in.atharva.notifier.model.ValidationError;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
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
        return badRequest("request body is missing or is not valid JSON");
    }

    /** listmonk refused the send: pass on its status and reason. */
    @ExceptionHandler(WishDeliveryException.class)
    public ResponseEntity<FailedResult> deliveryFailed(WishDeliveryException e) {
        return ResponseEntity.status(e.getStatus())
                .body(new FailedResult(FailedResult.StatusEnum.FAILED, e.getEmail(), e.getListmonkResponse()));
    }

    private static ResponseEntity<ValidationError> badRequest(String message) {
        log.info("Rejected request: {}", message);
        return ResponseEntity.badRequest().body(new ValidationError(message));
    }

    private static String describe(FieldError error) {
        return error.getField() + " " + error.getDefaultMessage();
    }
}
