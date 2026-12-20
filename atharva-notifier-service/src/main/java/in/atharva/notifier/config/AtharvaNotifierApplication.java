package in.atharva.notifier.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Settings are read from config/application.yml in the folder the app is started from
 * (a standard Spring Boot location), on top of the defaults built into the jar.
 * Environment variables override both.
 */
// This class lives in the config package, so point scanning at the whole app:
// otherwise only in.atharva.notifier.config.* would be found and the API would 404.
@SpringBootApplication(scanBasePackages = "in.atharva.notifier")
@ConfigurationPropertiesScan("in.atharva.notifier")
@EnableScheduling
public class AtharvaNotifierApplication {

    public static void main(String[] args) {
        SpringApplication.run(AtharvaNotifierApplication.class, args);
    }
}
