package bg.bulnao.trbg.m11.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.domain.NomenclatureValue;
import bg.bulnao.trbg.m11.domain.NomenclatureValueAdded;
import bg.bulnao.trbg.m11.domain.NomenclatureValueDeactivated;
import bg.bulnao.trbg.m11.port.in.AddNomenclatureValue;
import bg.bulnao.trbg.m11.port.in.ManageNomenclature;
import bg.bulnao.trbg.m11.port.in.ReadNomenclature;
import bg.bulnao.trbg.m11.port.out.NomenclatureRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * М11 разчита на М12 (журнала) за одит на промените в номенклатурите — извиква
 * само публичния входен порт {@link AppendJournalEntry}, не докосва вътрешностите на М12.
 * Това е примерът за "хоризонтален" модул, ползван от друг хоризонтален модул.
 */
@Service
public class NomenclatureService implements AddNomenclatureValue, ReadNomenclature, ManageNomenclature {

    private final NomenclatureRepository repository;
    private final AppendJournalEntry journal;

    public NomenclatureService(NomenclatureRepository repository, AppendJournalEntry journal) {
        this.repository = repository;
        this.journal = journal;
    }

    @Override
    @Transactional
    public NomenclatureValue add(NomenclatureType type, String code, String name,
                                  LocalDate validFrom, Actor actor) {
        requireNoOverlap(type, code, validFrom);
        NomenclatureValue value = new NomenclatureValue(
                RegistryIdentifier.generate(), type, code, name, validFrom, null);
        repository.save(value);

        NomenclatureValueAdded event = NomenclatureValueAdded.of(value, actor);
        String payloadJson = PayloadJson.serialize(new NomenclaturePayload(type, code, name, validFrom));
        journal.append(event, payloadJson);

        return value;
    }

    @Override
    @Transactional(readOnly = true)
    public List<NomenclatureValue> activeOn(NomenclatureType type, LocalDate date) {
        return repository.findByType(type, date);
    }

    @Override
    @Transactional(readOnly = true)
    public List<NomenclatureValue> listAll(NomenclatureType type) {
        return repository.findAllByType(type);
    }

    @Override
    @Transactional
    public NomenclatureValue deactivate(RegistryIdentifier id, LocalDate validUntil, Actor actor) {
        NomenclatureValue current = repository.findById(id)
                .orElseThrow(() -> new DomainException("Няма номенклатурна стойност с идентификатор " + id));
        // Веднъж деактивирана стойност не се "премества" — повторно извикване тихо би я
        // "реактивирало" за междинния период (виж код ревюто от 2026-09-05).
        if (current.validUntil().isPresent()) {
            throw new DomainException("Стойността вече е деактивирана от " + current.validUntil().get() + ".");
        }
        NomenclatureValue deactivated = current.deactivated(validUntil);
        repository.save(deactivated);

        NomenclatureValueDeactivated event = NomenclatureValueDeactivated.of(deactivated, actor);
        String payloadJson = PayloadJson.serialize(new DeactivationPayload(deactivated.type(), deactivated.code(), validUntil));
        journal.append(event, payloadJson);

        return deactivated;
    }

    /** {@code UNIQUE(type, code, valid_from)} пази само от идентичен {@code validFrom} —
     * не и от застъпващи се периоди на валидност за същия код (виж код ревюто от
     * 2026-09-05). Новата стойност винаги е отворена ("докрай"), затова застъпва ли се,
     * стига да съществува активна/бъдеща стойност със същия код, чийто край не е преди
     * новото начало. */
    private void requireNoOverlap(NomenclatureType type, String code, LocalDate validFrom) {
        boolean overlaps = repository.findAllByType(type).stream()
                .filter(v -> v.code().equals(code))
                .anyMatch(v -> v.validUntil().isEmpty() || v.validUntil().get().isAfter(validFrom));
        if (overlaps) {
            throw new DomainException("Вече има застъпваща се по валидност стойност \"%s\" за номенклатура %s."
                    .formatted(code, type));
        }
    }

    @Override
    @Transactional
    public NomenclatureValue reorder(RegistryIdentifier id, int sortOrder, Actor actor) {
        NomenclatureValue current = repository.findById(id)
                .orElseThrow(() -> new DomainException("Няма номенклатурна стойност с идентификатор " + id));
        NomenclatureValue reordered = current.withSortOrder(sortOrder);
        repository.save(reordered);
        return reordered;
    }

    /** Journal payload за добавяне на номенклатурна стойност (чл. 12, ал. 3 НОИИСРЕАУ). */
    private record NomenclaturePayload(NomenclatureType type, String code, String name, LocalDate validFrom) {
    }

    /** Journal payload за деактивиране на номенклатурна стойност (чл. 12, ал. 3 НОИИСРЕАУ). */
    private record DeactivationPayload(NomenclatureType type, String code, LocalDate validUntil) {
    }
}

