package in.atharva.notifier.client.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** A subscriber as returned by GET /api/subscribers/{id} (inside "data"). */
public record ListmonkSubscriberDetail(
        long id,
        String email,
        String name,
        String status,
        Map<String, Object> attribs,
        List<ListRef> lists,
        @JsonProperty("created_at") OffsetDateTime createdAt,
        @JsonProperty("updated_at") OffsetDateTime updatedAt) {

    /** One list subscription. */
    public record ListRef(
            long id,
            @JsonProperty("subscription_status") String subscriptionStatus) {

        public boolean isUnsubscribed() {
            return "unsubscribed".equals(subscriptionStatus);
        }
    }

    /** Body of GET /api/subscribers/{id}: {"data": {...}}. */
    public record Response(ListmonkSubscriberDetail data) {}

    /** Body of GET /api/subscribers: {"data": {"results": [...], "total": n, ...}}. */
    public record PageResponse(PageData data) {}

    public record PageData(
            List<ListmonkSubscriberDetail> results,
            long total,
            int page,
            @JsonProperty("per_page") int perPage) {}
}
