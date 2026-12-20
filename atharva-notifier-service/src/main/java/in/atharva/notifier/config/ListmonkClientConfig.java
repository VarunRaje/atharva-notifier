package in.atharva.notifier.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

/** Builds the HTTP client used to call the listmonk API. */
@Slf4j
@Configuration
public class ListmonkClientConfig {

    /** Give up on listmonk instead of hanging (sends, lookups and the health check). */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(20);

    @Bean
    public RestClient listmonkRestClient(RestClient.Builder builder, ListmonkProperties properties) {
        log.info("listmonk client ready: {} as user '{}', birthday template {}",
                properties.url(), properties.username(), properties.birthdayTemplateId());

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(READ_TIMEOUT);

        return builder
                .baseUrl(properties.url())
                .requestFactory(requestFactory)
                .defaultHeaders(headers -> headers.setBasicAuth(properties.username(), properties.token()))
                .build();
    }
}
