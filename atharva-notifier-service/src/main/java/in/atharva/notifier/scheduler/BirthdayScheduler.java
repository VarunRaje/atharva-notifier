package in.atharva.notifier.scheduler;

import in.atharva.notifier.service.BirthdayService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Sends the day's birthday wishes on a schedule (8:00 AM India time by default). */
@Slf4j
@Component
@RequiredArgsConstructor
public class BirthdayScheduler {

    private final BirthdayService birthdayService;

    @Scheduled(cron = "${birthday.cron:0 0 8 * * *}", zone = "Asia/Kolkata")
    public void sendDailyWishes() {
        log.info("Daily birthday run started");
        try {
            birthdayService.sendTodaysWishes(false);
        } catch (Exception e) {
            // e.g. listmonk unreachable: log it; the next run is tomorrow
            log.error("Daily birthday run failed", e);
        }
    }
}
