package bg.bulnao.trbg.m11.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.domain.NomenclatureValue;
import bg.bulnao.trbg.m11.port.out.NomenclatureRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class NomenclatureServiceTest {

    private NomenclatureRepository repository;
    private AppendJournalEntry journal;
    private NomenclatureService service;
    private final Actor actor = new Actor.Person("admin-1", Actor.Role.ADMINISTRATOR);

    @BeforeEach
    void setUp() {
        repository = mock(NomenclatureRepository.class);
        journal = mock(AppendJournalEntry.class);
        service = new NomenclatureService(repository, journal);
    }

    @Test
    void add_saves_value_and_journals_it() {
        NomenclatureValue added = service.add(
                NomenclatureType.LEGAL_FORM, "KD", "Командитно дружество", LocalDate.of(2026, 1, 1), actor);

        assertThat(added.code()).isEqualTo("KD");
        verify(repository).save(added);
        verify(journal).append(any(), any());
    }

    @Test
    void listAll_delegates_to_repository_findAllByType() {
        NomenclatureValue v = new NomenclatureValue(
                RegistryIdentifier.generate(), NomenclatureType.COUNTRY, "BG", "България",
                LocalDate.of(2020, 1, 1), null);
        when(repository.findAllByType(NomenclatureType.COUNTRY)).thenReturn(List.of(v));

        List<NomenclatureValue> result = service.listAll(NomenclatureType.COUNTRY);

        assertThat(result).containsExactly(v);
    }

    @Test
    void deactivate_sets_validUntil_saves_and_journals() {
        RegistryIdentifier id = RegistryIdentifier.generate();
        NomenclatureValue existing = new NomenclatureValue(
                id, NomenclatureType.LEGAL_FORM, "ET", "Едноличен търговец", LocalDate.of(2020, 1, 1), null);
        when(repository.findById(id)).thenReturn(Optional.of(existing));

        NomenclatureValue result = service.deactivate(id, LocalDate.of(2026, 6, 1), actor);

        assertThat(result.validUntil()).contains(LocalDate.of(2026, 6, 1));
        verify(repository).save(result);
        verify(journal).append(any(), any());
    }

    @Test
    void deactivate_unknown_id_throws() {
        RegistryIdentifier id = RegistryIdentifier.generate();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deactivate(id, LocalDate.of(2026, 6, 1), actor))
                .isInstanceOf(bg.bulnao.trbg.kernel.DomainException.class);
    }
}

