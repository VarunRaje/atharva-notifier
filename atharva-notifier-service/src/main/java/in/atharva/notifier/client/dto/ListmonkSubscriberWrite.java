package in.atharva.notifier.client.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

/**
 * Body of POST /api/subscribers and PUT /api/subscribers/{id}.
 * A PUT replaces everything: all fields must be set, or listmonk drops what's missing
 * (an empty "lists" removes the subscriber from every list).
 */
public record ListmonkSubscriberWrite(
        String email,
        String name,
        String status,
        List<Long> lists,
        Map<String, Object> attribs,
        @JsonProperty("preconfirm_subscriptions") boolean preconfirmSubscriptions) {

    /** Body of the POST response: only the new subscriber's ID is read. */
    public record Created(Data data) {
        public record Data(long id) {}
    }
}
