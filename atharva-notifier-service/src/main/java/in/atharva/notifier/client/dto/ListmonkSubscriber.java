package in.atharva.notifier.client.dto;

/** A listmonk subscriber, as returned by GET /api/subscribers (only the fields we use). */
public record ListmonkSubscriber(long id, String email, String name) {}
