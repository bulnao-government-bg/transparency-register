package bg.bulnao.trbg.m03.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m03.domain.ReconciliationItem;
import bg.bulnao.trbg.m03.domain.ReconciliationRun;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Равнение на вписаните партиди с първичните регистри (чл. 5, ал. 9 от Наредбата) — пробно
 * пускане без промени, преглед, прилагане на избраните и отчет; служебно заличаване при
 * смърт/запрещение на ФЛ или прекратяване/заличаване на ЮЛ (чл. 8, ал. 2 ЗППИ) и синхронизация
 * на законните представители от ТР/БУЛСТАТ.
 */
public interface ReconcileExternalRegistries {

    /** Стартира пробно пускане във фонов режим. {@code DomainException} „Вече тече равнение.“ при течащо. */
    UUID startPreview(Actor actor);

    /** Най-новите първи. */
    List<ReconciliationRun> runs();

    Optional<RunDetail> run(UUID runId);

    /** Прилага избраните партиди от готов преглед ({@code PREVIEW_READY}); останалите се отлагат. */
    void apply(UUID runId, Set<RegistryIdentifier> selected, Actor actor);

    /** Автоматично пускане: план + прилагане на всички действия без преглед. */
    void runAutomatically();

    record RunDetail(ReconciliationRun run, List<ReconciliationItem> items) {
    }
}
