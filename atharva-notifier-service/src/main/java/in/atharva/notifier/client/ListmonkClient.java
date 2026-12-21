package in.atharva.notifier.client;

import in.atharva.notifier.client.dto.ListmonkAbout;
import in.atharva.notifier.client.dto.ListmonkSubscriber;
import in.atharva.notifier.client.dto.ListmonkSubscriberDetail;
import in.atharva.notifier.client.dto.ListmonkSubscriberPage;
import in.atharva.notifier.client.dto.ListmonkSubscriberWrite;
import in.atharva.notifier.config.ListmonkProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Talks to the listmonk API. Errors from listmonk are thrown as Spring's
 * RestClientResponseException (with listmonk's status and body).
 */
@Slf4j
@Component
public class ListmonkClient {

    private final RestClient restClient;
    private final int templateId;

    public ListmonkClient(RestClient listmonkRestClient, ListmonkProperties properties) {
        this.restClient = listmonkRestClient;
        this.templateId = properties.birthdayTemplateId();
    }

    /**
     * Returns enabled subscribers whose "birthday" attribute (stored as YYYY-MM-DD,
     * e.g. 1985-12-20) has the same month and day as the given date.
     */
    public List<ListmonkSubscriber> findBirthdays(LocalDate date) {
        String monthDay = String.format("%02d-%02d", date.getMonthValue(), date.getDayOfMonth());
        String query = "subscribers.status = 'enabled' AND "
                + "RIGHT(subscribers.attribs->>'birthday', 5) = '" + monthDay + "'";
        log.debug("Looking up birthdays for {} with query: {}", monthDay, query);

        ListmonkSubscriberPage page = restClient.get()
                .uri(uri -> uri.path("/api/subscribers")
                        .queryParam("query", "{query}")
                        .queryParam("per_page", "all")
                        .build(query))
                .retrieve()
                .body(ListmonkSubscriberPage.class);

        return page == null ? List.of() : page.subscribers();
    }

    /** Sends the birthday transactional template to a subscriber, by ID. */
    public void sendBirthdayWish(ListmonkSubscriber subscriber) {
        log.debug("Sending birthday template {} to subscriber {} <{}>", templateId, subscriber.id(), subscriber.email());
        sendTx(Map.of(
                "subscriber_id", subscriber.id(),
                "template_id", templateId,
                "content_type", "html"));
    }

    /**
     * Sends the birthday transactional template to the subscriber with this email.
     * listmonk rejects the call if no such subscriber exists.
     */
    public void sendBirthdayWishToSubscriber(String email) {
        log.debug("Sending birthday template {} to subscriber <{}>", templateId, email);
        sendTx(Map.of(
                "subscriber_email", email,
                "template_id", templateId,
                "content_type", "html"));
    }

    /**
     * Sends the birthday transactional template to any email address, without looking
     * anyone up in listmonk's subscribers ("external" mode, listmonk v6.0.0+).
     *
     * In external mode the template's .Subscriber fields are empty apart from the email,
     * so the name goes in as data: the template reads .Tx.Data.name, and the subject is
     * overridden because the template's own subject uses .Subscriber.FirstName.
     *
     * @param firstName used in the greeting
     * @param fullName  passed to the template as .Tx.Data.full_name
     */
    public void sendBirthdayWishToAddress(String email, String firstName, String fullName) {
        log.debug("Sending birthday template {} to external address <{}> as '{}'", templateId, email, firstName);
        sendTx(Map.of(
                "subscriber_mode", "external",
                "subscriber_emails", List.of(email),
                "template_id", templateId,
                "content_type", "html",
                // The name is passed as data, not put into the subject text, so a
                // name containing {{ }} can't inject template code.
                "subject", "Happy Birthday, {{ .Tx.Data.name }}! 🎉",
                "data", Map.of(
                        "name", firstName,
                        "full_name", fullName,
                        "email", email)));
    }

    /**
     * Returns listmonk's version. Needs a reachable listmonk and valid API credentials,
     * so it doubles as a connectivity check (used by the health endpoint).
     */
    public String version() {
        ListmonkAbout about = restClient.get()
                .uri("/api/about")
                .retrieve()
                .body(ListmonkAbout.class);
        return about == null ? null : about.version();
    }

    /** Creates a subscriber and returns its ID. */
    public long createSubscriber(ListmonkSubscriberWrite subscriber) {
        log.debug("Creating subscriber <{}>", subscriber.email());
        ListmonkSubscriberWrite.Created created = restClient.post()
                .uri("/api/subscribers")
                .contentType(MediaType.APPLICATION_JSON)
                .body(subscriber)
                .retrieve()
                .body(ListmonkSubscriberWrite.Created.class);
        if (created == null || created.data() == null) {
            throw new IllegalStateException("listmonk returned no subscriber after creating <" + subscriber.email() + ">");
        }
        return created.data().id();
    }

    /** Returns the subscriber with this ID, including attributes and list subscriptions. */
    public ListmonkSubscriberDetail getSubscriber(long id) {
        ListmonkSubscriberDetail.Response response = restClient.get()
                .uri("/api/subscribers/{id}", id)
                .retrieve()
                .body(ListmonkSubscriberDetail.Response.class);
        if (response == null || response.data() == null) {
            throw new IllegalStateException("listmonk returned no data for subscriber " + id);
        }
        return response.data();
    }

    /**
     * Returns one page of subscribers, newest first.
     *
     * @param listId only subscribers of this list, or null for all
     */
    public ListmonkSubscriberDetail.PageData listSubscribers(int page, int perPage, Long listId) {
        ListmonkSubscriberDetail.PageResponse response = restClient.get()
                .uri(uri -> {
                    uri.path("/api/subscribers")
                            .queryParam("page", page)
                            .queryParam("per_page", perPage)
                            .queryParam("order_by", "created_at")
                            .queryParam("order", "desc");
                    if (listId != null) {
                        uri.queryParam("list_id", listId);
                    }
                    return uri.build();
                })
                .retrieve()
                .body(ListmonkSubscriberDetail.PageResponse.class);
        if (response == null || response.data() == null) {
            return new ListmonkSubscriberDetail.PageData(List.of(), 0, page, perPage);
        }
        return response.data();
    }

    /** Replaces the subscriber's data: every field of the body is written. */
    public void replaceSubscriber(long id, ListmonkSubscriberWrite subscriber) {
        log.debug("Updating subscriber {} <{}>", id, subscriber.email());
        restClient.put()
                .uri("/api/subscribers/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .body(subscriber)
                .retrieve()
                .toBodilessEntity();
    }

    /** Deletes the subscriber permanently. */
    public void deleteSubscriber(long id) {
        log.debug("Deleting subscriber {}", id);
        restClient.delete()
                .uri("/api/subscribers/{id}", id)
                .retrieve()
                .toBodilessEntity();
    }

    private void sendTx(Map<String, Object> body) {
        restClient.post()
                .uri("/api/tx")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }
}
