package in.atharva.notifier.service;

import in.atharva.notifier.client.ListmonkClient;
import in.atharva.notifier.client.dto.ListmonkSubscriberDetail;
import in.atharva.notifier.client.dto.ListmonkSubscriberWrite;
import in.atharva.notifier.exception.InvalidRequestException;
import in.atharva.notifier.exception.ListmonkRequestException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Adds, updates and deletes listmonk subscribers. The birthday is kept in the
 * subscriber's "birthday" attribute (YYYY-MM-DD), which the daily birthday run reads.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubscriberService {

    public static final String BIRTHDAY_ATTRIBUTE = "birthday";
    private static final String DEFAULT_STATUS = "enabled";

    /**
     * Subscriptions are confirmed straight away: these are clients added by Atharva,
     * so no opt-in email is sent for double opt-in lists.
     */
    private static final boolean PRECONFIRM = true;

    private final ListmonkClient listmonk;

    /** A subscriber to create. birthday, status and lists may be null. */
    public record NewSubscriber(String email, String name, LocalDate birthday, String status, List<Long> lists) {}

    /** Changes to a subscriber. Null fields are left as they are. */
    public record SubscriberChanges(String email, String name, LocalDate birthday, String status, List<Long> lists) {}

    /** One page of subscribers. */
    public record Page(List<ListmonkSubscriberDetail> subscribers, long total, int page, int perPage) {}

    /** Returns the subscriber with this ID. */
    public ListmonkSubscriberDetail get(long id) {
        return callListmonk(() -> listmonk.getSubscriber(id));
    }

    /**
     * Returns one page of subscribers, newest first.
     *
     * @param listId only subscribers of this list, or null for all
     */
    public Page list(int page, int perPage, Long listId) {
        ListmonkSubscriberDetail.PageData data = callListmonk(() -> listmonk.listSubscribers(page, perPage, listId));
        List<ListmonkSubscriberDetail> subscribers = data.results() == null ? List.of() : data.results();
        // Echo what was asked for: listmonk's page fields aren't always filled in
        return new Page(subscribers, data.total(), page, perPage);
    }

    /** Creates the subscriber and returns it as listmonk stored it. */
    public ListmonkSubscriberDetail create(NewSubscriber subscriber) {
        String email = subscriber.email().trim();
        String name = requireName(subscriber.name());

        Map<String, Object> attribs = new LinkedHashMap<>();
        if (subscriber.birthday() != null) {
            attribs.put(BIRTHDAY_ATTRIBUTE, subscriber.birthday().toString());
        }
        ListmonkSubscriberWrite body = new ListmonkSubscriberWrite(
                email,
                name,
                subscriber.status() == null ? DEFAULT_STATUS : subscriber.status(),
                subscriber.lists() == null ? List.of() : subscriber.lists(),
                attribs,
                PRECONFIRM);

        long id = callListmonk(() -> listmonk.createSubscriber(body));
        log.info("Subscriber {} created: {} <{}>", id, name, email);
        return callListmonk(() -> listmonk.getSubscriber(id));
    }

    /**
     * Applies the changes and returns the updated subscriber. listmonk only offers a
     * full replace (PUT), so the current subscriber is read first and the changes are
     * merged into it: other attributes and list subscriptions are kept.
     */
    public ListmonkSubscriberDetail update(long id, SubscriberChanges changes) {
        ListmonkSubscriberDetail current = callListmonk(() -> listmonk.getSubscriber(id));

        Map<String, Object> attribs = new LinkedHashMap<>();
        if (current.attribs() != null) {
            attribs.putAll(current.attribs());
        }
        if (changes.birthday() != null) {
            attribs.put(BIRTHDAY_ATTRIBUTE, changes.birthday().toString());
        }
        List<Long> lists = changes.lists() != null
                ? changes.lists()
                : currentListIds(current);

        ListmonkSubscriberWrite body = new ListmonkSubscriberWrite(
                changes.email() != null ? changes.email().trim() : current.email(),
                changes.name() != null ? requireName(changes.name()) : current.name(),
                changes.status() != null ? changes.status() : current.status(),
                lists,
                attribs,
                PRECONFIRM);

        callListmonk(() -> {
            listmonk.replaceSubscriber(id, body);
            return null;
        });
        log.info("Subscriber {} updated", id);
        return callListmonk(() -> listmonk.getSubscriber(id));
    }

    /** Deletes the subscriber permanently. */
    public void delete(long id) {
        callListmonk(() -> {
            listmonk.deleteSubscriber(id);
            return null;
        });
        log.info("Subscriber {} deleted", id);
    }

    /**
     * IDs of every list the subscriber is on, unsubscribed ones included: listmonk keeps
     * an existing subscription's status on update, and leaving an ID out would delete
     * that subscription (and with it the record that the person unsubscribed).
     */
    private static List<Long> currentListIds(ListmonkSubscriberDetail subscriber) {
        if (subscriber.lists() == null) {
            return List.of();
        }
        return subscriber.lists().stream().map(ListmonkSubscriberDetail.ListRef::id).toList();
    }

    private static String requireName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidRequestException("name must not be blank");
        }
        return trimmed;
    }

    /** Runs a listmonk call; a refusal from listmonk becomes a ListmonkRequestException. */
    private static <T> T callListmonk(Supplier<T> call) {
        try {
            return call.get();
        } catch (RestClientResponseException e) {
            String reason = reason(e);
            log.warn("listmonk refused the request: {} {}", e.getStatusCode(), reason);
            throw new ListmonkRequestException(e.getStatusCode(), reason, e);
        }
    }

    /** listmonk's error message ({"message": "..."}), or the raw body. */
    private static String reason(RestClientResponseException e) {
        try {
            Map<?, ?> body = e.getResponseBodyAs(Map.class);
            if (body != null && body.get("message") != null) {
                return body.get("message").toString();
            }
        } catch (Exception ignored) {
            // not JSON: fall back to the raw body
        }
        String raw = e.getResponseBodyAsString().trim();
        return raw.isEmpty() ? e.getStatusText() : raw;
    }
}
