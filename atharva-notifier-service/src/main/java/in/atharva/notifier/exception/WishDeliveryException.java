package in.atharva.notifier.exception;

import lombok.Getter;
import org.springframework.http.HttpStatusCode;

/**
 * listmonk refused to send a wish. Answered with listmonk's own status code and a
 * FailedResult body carrying listmonk's reason.
 */
@Getter
public class WishDeliveryException extends RuntimeException {

    private final String email;
    private final HttpStatusCode status;
    private final String listmonkResponse;

    public WishDeliveryException(String email, HttpStatusCode status, String listmonkResponse, Throwable cause) {
        super("listmonk refused the wish to <" + email + ">: " + status + " " + listmonkResponse, cause);
        this.email = email;
        this.status = status;
        this.listmonkResponse = listmonkResponse;
    }
}
