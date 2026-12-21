package in.atharva.notifier.web.delegate;

import in.atharva.notifier.api.SubscribersApiDelegate;
import in.atharva.notifier.client.dto.ListmonkSubscriberDetail;
import in.atharva.notifier.model.Subscriber;
import in.atharva.notifier.model.SubscriberCreateRequest;
import in.atharva.notifier.model.SubscriberPage;
import in.atharva.notifier.model.SubscriberStatus;
import in.atharva.notifier.model.SubscriberUpdateRequest;
import in.atharva.notifier.service.SubscriberService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Implements the Subscribers endpoints generated from openapi.yaml: maps the request
 * models to the service, and listmonk's subscriber to the Subscriber response model.
 * Errors are thrown as exceptions and turned into responses by GlobalExceptionHandler.
 */
@Service
@RequiredArgsConstructor
public class SubscribersApiDelegateImpl implements SubscribersApiDelegate {

    private final SubscriberService subscriberService;

    /** GET /subscribers */
    @Override
    public ResponseEntity<SubscriberPage> listSubscribers(Integer page, Integer perPage, Long listId) {
        SubscriberService.Page result = subscriberService.list(
                page == null ? 1 : page,
                perPage == null ? 50 : perPage,
                listId);
        List<Subscriber> subscribers = result.subscribers().stream()
                .map(SubscribersApiDelegateImpl::toModel)
                .toList();
        return ResponseEntity.ok(new SubscriberPage(subscribers, result.total(), result.page(), result.perPage()));
    }

    /** GET /subscribers/{id} */
    @Override
    public ResponseEntity<Subscriber> getSubscriber(Long id) {
        return ResponseEntity.ok(toModel(subscriberService.get(id)));
    }

    /** POST /subscribers */
    @Override
    public ResponseEntity<Subscriber> createSubscriber(SubscriberCreateRequest request) {
        ListmonkSubscriberDetail created = subscriberService.create(new SubscriberService.NewSubscriber(
                request.getEmail(),
                request.getName(),
                request.getBirthday(),
                statusOf(request.getStatus()),
                request.getLists()));
        return ResponseEntity.created(URI.create("/subscribers/" + created.id()))
                .body(toModel(created));
    }

    /** PATCH /subscribers/{id} */
    @Override
    public ResponseEntity<Subscriber> updateSubscriber(Long id, SubscriberUpdateRequest request) {
        ListmonkSubscriberDetail updated = subscriberService.update(id, new SubscriberService.SubscriberChanges(
                request.getEmail(),
                request.getName(),
                request.getBirthday(),
                statusOf(request.getStatus()),
                request.getLists()));
        return ResponseEntity.ok(toModel(updated));
    }

    /** DELETE /subscribers/{id} */
    @Override
    public ResponseEntity<Void> deleteSubscriber(Long id) {
        subscriberService.delete(id);
        return ResponseEntity.noContent().build();
    }

    private static String statusOf(SubscriberStatus status) {
        return status == null ? null : status.getValue();
    }

    private static Subscriber toModel(ListmonkSubscriberDetail s) {
        List<Long> lists = s.lists() == null ? List.of() : s.lists().stream()
                .filter(list -> !list.isUnsubscribed())
                .map(ListmonkSubscriberDetail.ListRef::id)
                .toList();
        Subscriber model = new Subscriber(s.id(), s.email(), s.name(), s.status(), lists);
        model.setBirthday(birthdayOf(s));
        model.setCreatedAt(s.createdAt());
        model.setUpdatedAt(s.updatedAt());
        return model;
    }

    /** The "birthday" attribute as a date, or null if missing or not YYYY-MM-DD. */
    private static LocalDate birthdayOf(ListmonkSubscriberDetail s) {
        Object value = s.attribs() == null ? null : s.attribs().get(SubscriberService.BIRTHDAY_ATTRIBUTE);
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value.toString());
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
