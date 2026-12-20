package in.atharva.notifier.client.dto;

import java.util.List;

/** Body of GET /api/subscribers: {"data": {"results": [...]}}. */
public record ListmonkSubscriberPage(Data data) {

    public record Data(List<ListmonkSubscriber> results) {}

    /** The subscribers in the page, or an empty list. */
    public List<ListmonkSubscriber> subscribers() {
        if (data == null || data.results() == null) {
            return List.of();
        }
        return data.results();
    }
}
