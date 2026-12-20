package in.atharva.notifier.exception;

/** The request is invalid. Answered with 400 and a ValidationError body. */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
