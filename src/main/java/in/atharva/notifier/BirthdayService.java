package in.atharva.notifier;

import in.atharva.notifier.ListmonkClient.Subscriber;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Finds today's birthdays and sends the wishes. */
@Service
public class BirthdayService {

    private static final Logger log = LoggerFactory.getLogger(BirthdayService.class);
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private final ListmonkClient listmonk;

    public BirthdayService(ListmonkClient listmonk) {
        this.listmonk = listmonk;
    }

    /** Runs every day at 8:00 AM India time. */
    @Scheduled(cron = "${birthday.cron:0 0 8 * * *}", zone = "Asia/Kolkata")
    public void sendDailyWishes() {
        sendWishes(false);
    }

    /**
     * Sends a birthday wish to everyone whose birthday is today.
     *
     * @param dryRun true = only list who would get a wish, send nothing
     * @return one line per person, e.g. "sent: Priya Kulkarni <priya@example.com>"
     */
    public List<String> sendWishes(boolean dryRun) {
        LocalDate today = LocalDate.now(INDIA);
        List<Subscriber> people = listmonk.findBirthdays(today);
        log.info("{} birthday(s) on {}", people.size(), today);

        List<String> report = new ArrayList<>();
        for (Subscriber person : people) {
            String who = person.name() + " <" + person.email() + ">";
            if (dryRun) {
                report.add("would send: " + who);
                continue;
            }
            try {
                listmonk.sendBirthdayWish(person);
                report.add("sent: " + who);
            } catch (Exception e) {
                report.add("failed: " + who + " - " + e.getMessage());
            }
        }
        report.forEach(log::info);
        return report;
    }
}
