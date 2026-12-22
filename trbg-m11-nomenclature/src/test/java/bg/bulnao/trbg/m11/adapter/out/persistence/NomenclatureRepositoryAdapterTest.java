package bg.bulnao.trbg.m11.adapter.out.persistence;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.domain.NomenclatureValue;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Покрива само превода на суровия SQL UNIQUE(type, code, valid_from) конфликт (V2) в
 * дружелюбен {@link DomainException} — останалото в адаптера е тънко делегиране. */
class NomenclatureRepositoryAdapterTest {

    @Test
    void save_translates_duplicate_key_violation_into_domain_exception() {
        NomenclatureJpaRepository jpaRepository = mock(NomenclatureJpaRepository.class);
        when(jpaRepository.save(any())).thenThrow(new DataIntegrityViolationException("duplicate key"));
        NomenclatureRepositoryAdapter adapter = new NomenclatureRepositoryAdapter(jpaRepository);
        NomenclatureValue value = new NomenclatureValue(
                RegistryIdentifier.generate(), NomenclatureType.TYPEID, "EGN", "ЕГН", LocalDate.of(2026, 1, 1), null);

        assertThatThrownBy(() -> adapter.save(value))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("EGN")
                .hasMessageContaining("2026-01-01");
    }
}
