package in.atharva.notifier.exception;

import lombok.Getter;
import org.springframework.http.HttpStatusCode;

/**
 * listmonk refused a subscriber request (e.g. email already exists, unknown ID).
 * Answered with listmonk's own status code and an ApiError body with its reason.
 */
@Getter
public class ListmonkRequestException extends RuntimeException {

    private final HttpStatusCode status;
    private final String reason;

    public ListmonkRequestException(HttpStatusCode status, String reason, Throwable cause) {
        super("listmonk refused the request: " + status + " " + reason, cause);
        this.status = status;
        this.reason = reason;
    }
}
