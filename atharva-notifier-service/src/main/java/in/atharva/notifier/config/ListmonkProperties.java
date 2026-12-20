package in.atharva.notifier.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * listmonk connection settings ("listmonk.*"), provided from outside:
 * environment variables (LISTMONK_URL, ...) or config/application-local.yml.
 * The app refuses to start if any is missing.
 */
@Validated
@ConfigurationProperties(prefix = "listmonk")
public record ListmonkProperties(
        @NotBlank String url,
        @NotBlank String username,
        @NotBlank String token,
        @NotNull @Positive Integer birthdayTemplateId) {

    /** Never print the token. */
    @Override
    public String toString() {
        return "ListmonkProperties[url=" + url + ", username=" + username
                + ", birthdayTemplateId=" + birthdayTemplateId + "]";
    }
}
