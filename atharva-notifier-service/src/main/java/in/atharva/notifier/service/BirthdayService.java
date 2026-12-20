package in.atharva.notifier.service;

import in.atharva.notifier.client.ListmonkClient;
import in.atharva.notifier.client.dto.ListmonkSubscriber;
import in.atharva.notifier.exception.InvalidRequestException;
import in.atharva.notifier.exception.WishDeliveryException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Business logic for birthday wishes. Used by the API delegate and the daily scheduler. */
@Slf4j
@Service
@RequiredArgsConstructor
public class BirthdayService {

    public static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private final ListmonkClient listmonk;

    /**
     * Sends a birthday wish to every subscriber whose birthday is today (India time).
     * A failure for one person doesn't stop the others.
     *
     * @param dryRun true = only list who would get a wish, send nothing
     * @return one line per person, e.g. "sent: Priya Kulkarni <priya@example.com>"
     */
    public List<String> sendTodaysWishes(boolean dryRun) {
        LocalDate today = LocalDate.now(INDIA);
        List<ListmonkSubscriber> people = listmonk.findBirthdays(today);
        log.info("{} birthday(s) on {}", people.size(), today);

        List<String> report = new ArrayList<>();
        for (ListmonkSubscriber person : people) {
            String who = person.name() + " <" + person.email() + ">";
            if (dryRun) {
                report.add("would send: " + who);
                continue;
            }
            try {
                listmonk.sendBirthdayWish(person);
                report.add("sent: " + who);
            } catch (Exception e) {
                log.error("Birthday wish to {} failed", who, e);
                report.add("failed: " + who + " - " + e.getMessage());
            }
        }
        report.forEach(log::info);
        return report;
    }

    /**
     * Sends a wish to the existing listmonk subscriber with this email, on any day.
     *
     * @return the email as used (trimmed)
     */
    public String sendWishToSubscriber(String email) {
        String address = requireEmail(email);
        try {
            listmonk.sendBirthdayWishToSubscriber(address);
        } catch (RestClientResponseException e) {
            throw deliveryFailed(address, e);
        }
        log.info("Birthday wish sent to subscriber <{}>", address);
        return address;
    }

    /**
     * Sends a wish to any name and email; the person need not be a listmonk subscriber.
     *
     * @return the name and email as used (trimmed)
     */
    public Recipient sendWish(String name, String email) {
        String fullName = name == null ? "" : name.trim();
        if (fullName.isEmpty()) {
            throw new InvalidRequestException("name is required");
        }
        String address = requireEmail(email);
        String firstName = fullName.split("\\s+")[0];
        try {
            listmonk.sendBirthdayWishToAddress(address, firstName, fullName);
        } catch (RestClientResponseException e) {
            throw deliveryFailed(address, e);
        }
        log.info("Birthday wish sent to {} <{}>", fullName, address);
        return new Recipient(fullName, address);
    }

    /** Who a wish went to. */
    public record Recipient(String name, String email) {}

    private static String requireEmail(String email) {
        String address = email == null ? "" : email.trim();
        if (!EMAIL.matcher(address).matches()) {
            throw new InvalidRequestException("email is missing or not a valid email address");
        }
        return address;
    }

    private static WishDeliveryException deliveryFailed(String email, RestClientResponseException e) {
        String reason = e.getResponseBodyAsString().trim();
        log.warn("Birthday wish to <{}> failed: {} {}", email, e.getStatusCode(), reason);
        return new WishDeliveryException(email, e.getStatusCode(), reason, e);
    }
}
