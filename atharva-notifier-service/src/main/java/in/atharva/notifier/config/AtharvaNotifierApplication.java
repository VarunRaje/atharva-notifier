package in.atharva.notifier.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.Map;

/**
 * Settings files live in ./conf/ (relative to the folder the app is started from):
 * conf/application.yml and conf/application-{profile}.yml, e.g. application-prod.yml
 * when SPRING_PROFILES_ACTIVE=prod. No settings file is built into the jar, so the
 * app needs this folder. Environment variables override everything.
 */
// This class lives in the config package, so point scanning at the whole app:
// otherwise only in.atharva.notifier.config.* would be found and the API would 404.
@SpringBootApplication(scanBasePackages = "in.atharva.notifier")
@ConfigurationPropertiesScan("in.atharva.notifier")
@EnableScheduling
public class AtharvaNotifierApplication {

    /** Folder holding application.yml and application-{profile}.yml. */
    static final String CONFIG_FOLDER = "optional:file:./conf/";

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(AtharvaNotifierApplication.class);
        // Spring Boot only looks in ./config/ by itself; add ./conf/. A default property,
        // so SPRING_CONFIG_ADDITIONAL_LOCATION or --spring.config.additional-location
        // can still point somewhere else.
        app.setDefaultProperties(Map.of("spring.config.additional-location", CONFIG_FOLDER));
        app.run(args);
    }
}
