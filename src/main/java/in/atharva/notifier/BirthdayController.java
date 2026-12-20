package in.atharva.notifier;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

/**
 * Sends birthday wishes on demand.
 *
 *   POST /birthdays/send?dryRun=true          list today's birthdays, send nothing
 *   POST /birthdays/send                      send today's wishes now
 *   POST /birthdays/send-to?email=a@b.com     send a wish to one subscriber, any day
 *   POST /birthdays/wish  {"name","email"}    send a wish to anyone, no subscriber needed
 */
@RestController
public class BirthdayController {

    private final BirthdayService birthdayService;
    private final ListmonkClient listmonk;

    public BirthdayController(BirthdayService birthdayService, ListmonkClient listmonk) {
        this.birthdayService = birthdayService;
        this.listmonk = listmonk;
    }

    @PostMapping("/birthdays/send")
    public List<String> send(@RequestParam(defaultValue = "false") boolean dryRun) {
        return birthdayService.sendWishes(dryRun);
    }

    @PostMapping("/birthdays/send-to")
    public ResponseEntity<Map<String, String>> sendTo(@RequestParam String email) {
        String address = email.trim();
        if (!address.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            return ResponseEntity.badRequest().body(Map.of("error", "not a valid email address: " + email));
        }
        try {
            listmonk.sendBirthdayWish(address);
            return ResponseEntity.ok(Map.of("status", "sent", "email", address));
        } catch (RestClientResponseException e) {
            // listmonk's own reason, e.g. the subscriber doesn't exist
            return ResponseEntity.status(e.getStatusCode())
                    .body(Map.of("status", "failed", "email", address, "error", e.getResponseBodyAsString()));
        }
    }

    /** Body of POST /birthdays/wish. */
    public record WishRequest(String name, String email) {}

    /**
     * Sends a birthday wish to the name and email in the request body. The person does
     * not need to be a listmonk subscriber.
     *
     *   POST /birthdays/wish
     *   {"name": "Priya Kulkarni", "email": "priya@example.com"}
     */
    @PostMapping("/birthdays/wish")
    public ResponseEntity<Map<String, String>> wish(@RequestBody(required = false) WishRequest request) {
        if (request == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "body must be JSON with \"name\" and \"email\""));
        }
        String name = request.name() == null ? "" : request.name().trim();
        String email = request.email() == null ? "" : request.email().trim();
        if (name.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "\"name\" is required"));
        }
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            return ResponseEntity.badRequest().body(Map.of("error", "\"email\" is missing or not a valid email address"));
        }
        try {
            listmonk.sendBirthdayWish(email, name);
            return ResponseEntity.ok(Map.of("status", "sent", "name", name, "email", email));
        } catch (RestClientResponseException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(Map.of("status", "failed", "email", email, "error", e.getResponseBodyAsString()));
        }
    }
}
