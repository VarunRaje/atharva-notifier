package in.atharva.notifier;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AtharvaNotifierApplication {

    /** Folder holding application.yml, relative to where the app is started. */
    private static final String CONFIG_LOCATION = "file:./conf/";

    public static void main(String[] args) {
        // Load settings from ./conf/application.yml unless another location was given
        // as a system property or the SPRING_CONFIG_ADDITIONAL_LOCATION environment variable.
        if (System.getProperty("spring.config.additional-location") == null
                && System.getenv("SPRING_CONFIG_ADDITIONAL_LOCATION") == null) {
            System.setProperty("spring.config.additional-location", CONFIG_LOCATION);
        }
        SpringApplication.run(AtharvaNotifierApplication.class, args);
    }
}
