package bg.bulnao.trbg.m03.adapter.in.scheduler;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m03.port.in.ReconcileExternalRegistries;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Месечно автоматично равнение на вписаните партиди срещу първичните регистри през М09
 * (чл. 5, ал. 9 от Наредбата) — служебно заличаване при смърт/запрещение на ФЛ или
 * прекратяване/заличаване на ЮЛ (чл. 8, ал. 2 ЗППИ) и синхронизация на законните
 * представители, всичко без преглед; отчетът остава в историята на пусканията. При
 * {@code test}/{@code prod} режим на RegiX това са реални SOAP извиквания (пълен цикъл,
 * пауза между тях чрез {@code trbg.regix.reconcile-delay-ms}) — затова месечно, не седмично
 * (виж docs/regix-integration.md § Равнение). Изключено по подразбиране
 * ({@code trbg.reconcile.auto-enabled=false}) — равнението се пуска ръчно от ADMINISTRATOR с преглед.
 */
@Component
class RegistrySubjectReconciliationScheduler {

    private static final Logger log = LoggerFactory.getLogger(RegistrySubjectReconciliationScheduler.class);

    private final ReconcileExternalRegistries reconcileExternalRegistries;

    private final boolean enabled;

    RegistrySubjectReconciliationScheduler(ReconcileExternalRegistries reconcileExternalRegistries,
                                           @Value("${trbg.reconcile.auto-enabled:false}") boolean enabled) {
        this.reconcileExternalRegistries = reconcileExternalRegistries;
        this.enabled = enabled;
    }

    @Scheduled(cron = "0 0 4 1 * *")
    void run() {
        if (!enabled) {
            return;
        }
        try {
            reconcileExternalRegistries.runAutomatically();
        } catch (DomainException e) {
            log.warn("Автоматичното равнение не е стартирано: {}", e.getMessage());
        }
    }
}
