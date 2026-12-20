package in.atharva.notifier.health;

import in.atharva.notifier.client.ListmonkClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;

/**
 * "listmonk" component of /actuator/health: UP when listmonk answers with our API
 * credentials, DOWN when it is unreachable or rejects them (wishes can't be sent then).
 */
@Slf4j
@Component("listmonk")
@RequiredArgsConstructor
public class ListmonkHealthIndicator implements HealthIndicator {

    private final ListmonkClient listmonk;

    @Override
    public Health health() {
        try {
            return Health.up()
                    .withDetail("version", String.valueOf(listmonk.version()))
                    .build();
        } catch (RestClientResponseException e) {
            log.warn("listmonk health check failed: {}", e.getStatusCode());
            // e.g. 403 = wrong API credentials
            return Health.down()
                    .withDetail("status", e.getStatusCode().value())
                    .withDetail("error", e.getStatusText())
                    .build();
        } catch (Exception e) {
            log.warn("listmonk health check failed: {}", e.toString());
            // Only the kind of failure (e.g. ConnectException, HttpTimeoutException):
            // the message would expose listmonk's internal URL on a public endpoint
            return Health.down()
                    .withDetail("error", rootCause(e).getClass().getSimpleName())
                    .build();
        }
    }

    private static Throwable rootCause(Throwable e) {
        Throwable cause = e;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }
}
