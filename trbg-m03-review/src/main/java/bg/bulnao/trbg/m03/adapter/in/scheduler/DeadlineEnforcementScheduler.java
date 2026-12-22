package bg.bulnao.trbg.m03.adapter.in.scheduler;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m02.port.in.ReviewDeregistrationRequests;
import bg.bulnao.trbg.m03.port.in.EnforceCorrectionDeadlines;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Ежедневна служебна проверка на просрочените указания за отстраняване на
 * нередовности (чл. 7, ал. 3 от Наредбата) — заличава заявените данни на
 * партидите, надхвърлили 7-дневния срок от {@code CorrectionsRequested}. Преди това напомня
 * на партидите, на които остават 1–2 дни (вътрешна кутия + е-писмо).
 */
@Component
class DeadlineEnforcementScheduler {

    private static final Logger log = LoggerFactory.getLogger(DeadlineEnforcementScheduler.class);

    private final EnforceCorrectionDeadlines enforceCorrectionDeadlines;
    private final ReviewDeregistrationRequests deregistrationRequests;

    DeadlineEnforcementScheduler(EnforceCorrectionDeadlines enforceCorrectionDeadlines,
                                 ReviewDeregistrationRequests deregistrationRequests) {
        this.enforceCorrectionDeadlines = enforceCorrectionDeadlines;
        this.deregistrationRequests = deregistrationRequests;
    }

    /** Стъпките са независими — пропаднала не спира следващите. */
    @Scheduled(cron = "0 0 3 * * *")
    void run() {
        step("Напомняния по чл. 7, ал. 3", () -> {
            int reminded = enforceCorrectionDeadlines.remindApproachingDeadlines(Actor.AutomatedSystem.TRBG);
            if (reminded > 0) {
                log.info("Напомняне за изтичащ срок по чл. 7, ал. 3: {} партиди.", reminded);
            }
        });
        step("Служебно изтриване по чл. 7, ал. 3", () -> {
            int deleted = enforceCorrectionDeadlines.enforce(Actor.AutomatedSystem.TRBG);
            if (deleted > 0) {
                log.info("Служебно заличаване на заявени данни: {} партиди извън 7-дневния срок по чл. 7, ал. 3.", deleted);
            }
        });
        step("Срокове по заявленията за заличаване", () -> {
            var d = deregistrationRequests.enforceDeadlines(Actor.AutomatedSystem.TRBG, true);
            if (d.expired() + d.reminded() + d.escalated() > 0) {
                log.info("Заявления за заличаване: {} отпаднали, {} напомняния, {} ескалации.", d.expired(), d.reminded(), d.escalated());
            }
        });
    }

    private static void step(String name, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            log.error("Нощна задача: „{}“ пропадна.", name, e);
        }
    }
}
