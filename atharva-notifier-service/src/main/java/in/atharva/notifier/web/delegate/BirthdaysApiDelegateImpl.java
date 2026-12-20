package in.atharva.notifier.web.delegate;

import in.atharva.notifier.api.BirthdaysApiDelegate;
import in.atharva.notifier.model.SentResult;
import in.atharva.notifier.model.WishRequest;
import in.atharva.notifier.model.WishSentResult;
import in.atharva.notifier.service.BirthdayService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Implements the endpoints generated from openapi.yaml. The generated
 * BirthdaysApiController handles HTTP and validation, then calls these methods;
 * each one calls the service and maps the result to the generated response model.
 * Errors are thrown as exceptions and turned into responses by GlobalExceptionHandler.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BirthdaysApiDelegateImpl implements BirthdaysApiDelegate {

    private final BirthdayService birthdayService;

    /** POST /birthdays/send */
    @Override
    public ResponseEntity<List<String>> sendTodaysWishes(Boolean dryRun) {
        boolean dry = Boolean.TRUE.equals(dryRun);
        log.info("On-demand birthday run requested (dryRun={})", dry);
        return ResponseEntity.ok(birthdayService.sendTodaysWishes(dry));
    }

    /** POST /birthdays/send-to */
    @Override
    public ResponseEntity<SentResult> sendWishToSubscriber(String email) {
        String address = birthdayService.sendWishToSubscriber(email);
        return ResponseEntity.ok(new SentResult(SentResult.StatusEnum.SENT, address));
    }

    /** POST /birthdays/wish */
    @Override
    public ResponseEntity<WishSentResult> sendWish(WishRequest wishRequest) {
        BirthdayService.Recipient to = birthdayService.sendWish(wishRequest.getName(), wishRequest.getEmail());
        return ResponseEntity.ok(new WishSentResult(WishSentResult.StatusEnum.SENT, to.name(), to.email()));
    }
}
