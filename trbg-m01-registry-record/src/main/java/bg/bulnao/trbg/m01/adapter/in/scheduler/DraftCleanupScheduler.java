package bg.bulnao.trbg.m01.adapter.in.scheduler;

import bg.bulnao.trbg.m01.port.in.CleanupDraftRegistrations;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Нощно служебно заличаване на недовършени партиди (DRAFT — вписването е започнато, но
 * декларацията по чл. 5, ал. 7 никога не е подадена, виж {@code RegistrationStatus.DRAFT}).
 * Различно от {@code DeadlineEnforcementScheduler} (М03, чл. 7, ал. 3) — там се статус-маркира
 * вече заявена партида, тук се трие изцяло нещо, което никога не е било официално заявено.
 *
 * <p><b>Изключено от 2026-08-20.</b> DRAFT вече е видима, resumable партида в "Моите
 * регистрации" (действие "Подай декларация" — виж {@code RegistryRecordService#findAccessibleBy}
 * и {@code SelfRegistrationPage}), не е чисто временна вътрешна междинна стъпка — безусловно
 * триене на ВСЯКА DRAFT всяка нощ вече би трило и легитимно, само временно паузирано вписване
 * на потребител, който планира да го довърши на следващия ден. {@code RegistryRecordEntity}
 * няма timestamp колона, затова "изтрий само остарелите" изисква Flyway миграция — оставено
 * извън обхвата на тази промяна; {@code CleanupDraftRegistrations} портът остава наличен за
 * бъдещо ръчно/admin-инициирано или age-based почистване. Засега партидите се трият само
 * служебно, ако потребителят изрично се откаже (виж бъдещ "Откажи вписването" поток, ако бъде
 * добавен) — не автоматично.
 */
@Component
class DraftCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(DraftCleanupScheduler.class);

    private final CleanupDraftRegistrations cleanupDraftRegistrations;

    DraftCleanupScheduler(CleanupDraftRegistrations cleanupDraftRegistrations) {
        this.cleanupDraftRegistrations = cleanupDraftRegistrations;
    }

    // @Scheduled умишлено премахнат — виж класовия javadoc по-горе.
    void run() {
        int deleted = cleanupDraftRegistrations.cleanupDrafts();
        if (deleted > 0) {
            log.info("Служебно заличаване на недовършени (DRAFT) партиди: {} бр.", deleted);
        }
    }
}
