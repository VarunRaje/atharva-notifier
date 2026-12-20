package in.atharva.notifier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Talks to the listmonk API. */
@Component
public class ListmonkClient {

    private final RestClient restClient;
    private final int templateId;

    public ListmonkClient(RestClient.Builder builder,
                          @Value("${listmonk.url}") String url,
                          @Value("${listmonk.username}") String username,
                          @Value("${listmonk.token}") String token,
                          @Value("${listmonk.birthday-template-id}") int templateId) {
        this.restClient = builder
                .baseUrl(url)
                .defaultHeaders(headers -> headers.setBasicAuth(username, token))
                .build();
        this.templateId = templateId;
    }

    /**
     * Returns enabled subscribers whose "birthday" attribute (stored as YYYY-MM-DD,
     * e.g. 1985-12-20) has the same month and day as the given date.
     */
    public List<Subscriber> findBirthdays(LocalDate date) {
        String monthDay = String.format("%02d-%02d", date.getMonthValue(), date.getDayOfMonth());
        String query = "subscribers.status = 'enabled' AND "
                + "RIGHT(subscribers.attribs->>'birthday', 5) = '" + monthDay + "'";

        SubscriberResponse response = restClient.get()
                .uri(uri -> uri.path("/api/subscribers")
                        .queryParam("query", "{query}")
                        .queryParam("per_page", "all")
                        .build(query))
                .retrieve()
                .body(SubscriberResponse.class);

        if (response == null || response.data() == null || response.data().results() == null) {
            return List.of();
        }
        return response.data().results();
    }

    /** Sends the birthday transactional template to one subscriber. */
    public void sendBirthdayWish(Subscriber subscriber) {
        restClient.post()
                .uri("/api/tx")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "subscriber_id", subscriber.id(),
                        "template_id", templateId,
                        "content_type", "html"))
                .retrieve()
                .toBodilessEntity();
    }

    /**
     * Sends the birthday transactional template to the subscriber with this email,
     * whatever their birthday. listmonk rejects the call if no such subscriber exists.
     */
    public void sendBirthdayWish(String email) {
        restClient.post()
                .uri("/api/tx")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "subscriber_email", email,
                        "template_id", templateId,
                        "content_type", "html"))
                .retrieve()
                .toBodilessEntity();
    }

    /**
     * Sends the birthday transactional template to any email address, without looking
     * anyone up in listmonk's subscribers ("external" mode, listmonk v5+).
     *
     * In external mode the template's .Subscriber fields are empty apart from the email,
     * so the name goes in as data: the template reads .Tx.Data.name, and the subject is
     * overridden because the template's own subject uses .Subscriber.FirstName.
     *
     * @param name the person's full name; the first word is used in the greeting
     */
    public void sendBirthdayWish(String email, String name) {
        String fullName = name.trim();
        String firstName = fullName.split("\\s+")[0];

        restClient.post()
                .uri("/api/tx")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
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
                                "email", email)))
                .retrieve()
                .toBodilessEntity();
    }

    public record Subscriber(long id, String email, String name) {}

    record SubscriberResponse(Data data) {}

    record Data(List<Subscriber> results) {}
}
