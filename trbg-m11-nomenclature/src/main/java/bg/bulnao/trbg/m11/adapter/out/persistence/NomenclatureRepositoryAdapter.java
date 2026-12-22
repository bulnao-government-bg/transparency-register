package bg.bulnao.trbg.m11.adapter.out.persistence;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.domain.NomenclatureValue;
import bg.bulnao.trbg.m11.port.out.NomenclatureRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Component
class NomenclatureRepositoryAdapter implements NomenclatureRepository {

    private final NomenclatureJpaRepository jpaRepository;

    NomenclatureRepositoryAdapter(NomenclatureJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    /** {@code UNIQUE(type, code, valid_from)} (V2) — вече съществуваща стойност с тази валидност
     * иначе пада с суров SQL 500 вместо дружелюбно съобщение. */
    @Override
    public void save(NomenclatureValue value) {
        try {
            jpaRepository.save(new NomenclatureValueEntity(
                    value.id().asUuid(), value.type().name(), value.code(), value.name(),
                    value.validFrom(), value.validUntil().orElse(null), value.sortOrder()));
        } catch (DataIntegrityViolationException e) {
            // Само реално UNIQUE(type, code, valid_from) удряне се докладва като "вече
            // съществува" — други constraint violations (напр. име, по-дълго от колоната)
            // погрешно се диагностицираха еднакво преди (виж код ревюто от 2026-09-05).
            String rootMessage = rootCauseMessage(e);
            if (rootMessage != null && rootMessage.toLowerCase().contains("duplicate key")) {
                throw new DomainException("Вече има стойност \"%s\" за номенклатура %s, валидна от %s."
                        .formatted(value.code(), value.type(), value.validFrom()));
            }
            throw new DomainException("Невалидни данни за номенклатурна стойност: " + rootMessage);
        }
    }

    private static String rootCauseMessage(Throwable e) {
        Throwable cause = e;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getMessage();
    }

    private static final Comparator<NomenclatureValue> DISPLAY_ORDER =
            Comparator.comparingInt(NomenclatureValue::sortOrder).thenComparing(NomenclatureValue::name);

    @Override
    public List<NomenclatureValue> findByType(NomenclatureType type, LocalDate activeOn) {
        return jpaRepository.findByType(type.name()).stream()
                .map(NomenclatureRepositoryAdapter::toDomain)
                .filter(v -> v.isActiveOn(activeOn))
                .sorted(DISPLAY_ORDER)
                .toList();
    }

    @Override
    public List<NomenclatureValue> findAllByType(NomenclatureType type) {
        return jpaRepository.findByType(type.name()).stream()
                .map(NomenclatureRepositoryAdapter::toDomain)
                .sorted(DISPLAY_ORDER)
                .toList();
    }

    @Override
    public Optional<NomenclatureValue> findById(RegistryIdentifier id) {
        return jpaRepository.findById(id.asUuid()).map(NomenclatureRepositoryAdapter::toDomain);
    }

    private static NomenclatureValue toDomain(NomenclatureValueEntity e) {
        return new NomenclatureValue(
                RegistryIdentifier.of(e.getId()), NomenclatureType.valueOf(e.getType()),
                e.getCode(), e.getName(), e.getValidFrom(), e.getValidUntil(), e.getSortOrder());
    }
}

