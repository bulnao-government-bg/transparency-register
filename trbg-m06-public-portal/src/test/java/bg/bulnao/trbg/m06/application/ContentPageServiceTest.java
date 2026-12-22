package bg.bulnao.trbg.m06.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m06.domain.ContentPage;
import bg.bulnao.trbg.m06.domain.ContentPageAttachment;
import bg.bulnao.trbg.m06.port.out.ContentPageAttachmentRepository;
import bg.bulnao.trbg.m06.port.out.ContentPageRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class ContentPageServiceTest {

    private static final Actor ACTOR = new Actor.Person("7501011232", Actor.Role.ADMINISTRATOR);
    private static final String PDF = "application/pdf";

    private final ContentPageRepository repository = mock(ContentPageRepository.class);
    private final ContentPageAttachmentRepository attachmentRepository = mock(ContentPageAttachmentRepository.class);
    private final AppendJournalEntry journal = mock(AppendJournalEntry.class);
    private final ContentPageService service = new ContentPageService(repository, attachmentRepository, journal);

    @Test
    void edit_updates_title_and_body_and_journals() {
        ContentPage existing = new ContentPage("faq", "Стар въпрос", "старо тяло", Instant.EPOCH, "система");
        when(repository.findBySlug("faq")).thenReturn(Optional.of(existing));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ContentPage saved = service.edit("faq", "  Нов въпрос  ", "## Ново\n\nтяло", ACTOR);

        assertThat(saved.title()).isEqualTo("Нов въпрос");
        assertThat(saved.bodyMarkdown()).isEqualTo("## Ново\n\nтяло");
        assertThat(saved.updatedBy()).isEqualTo("7501011232");
        verify(journal).append(argThat(e -> e.eventType().equals("ContentPageEdited")), any());
    }

    @Test
    void edit_rejects_unknown_slug() {
        when(repository.findBySlug("does-not-exist")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.edit("does-not-exist", "Т", "тяло", ACTOR))
                .isInstanceOf(DomainException.class);
        verify(repository, never()).save(any());
        verifyNoInteractions(journal);
    }

    @Test
    void edit_rejects_blank_body() {
        when(repository.findBySlug("faq"))
                .thenReturn(Optional.of(new ContentPage("faq", "Въпрос", "тяло", Instant.EPOCH, "система")));

        assertThatThrownBy(() -> service.edit("faq", "Въпрос", "   ", ACTOR))
                .isInstanceOf(DomainException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void edit_of_same_slug_produces_stable_aggregate_id() {
        var first = bg.bulnao.trbg.m06.domain.event.ContentPageEdited.of("faq", ACTOR);
        var second = bg.bulnao.trbg.m06.domain.event.ContentPageEdited.of("faq", ACTOR);
        var other = bg.bulnao.trbg.m06.domain.event.ContentPageEdited.of("cookies", ACTOR);
        assertThat(first.aggregateId()).isEqualTo(second.aggregateId());
        assertThat(first.aggregateId()).isNotEqualTo(other.aggregateId());
    }

    @Test
    void add_attachment_validates_page_saves_and_journals() {
        when(repository.findBySlug("guidelines"))
                .thenReturn(Optional.of(new ContentPage("guidelines", "Указания", "тяло", Instant.EPOCH, "система")));
        when(attachmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var info = service.add("guidelines", "rakovodstvo.pdf", PDF, new byte[]{1, 2, 3}, ACTOR);

        assertThat(info.fileName()).isEqualTo("rakovodstvo.pdf");
        assertThat(info.byteSize()).isEqualTo(3);
        verify(journal).append(argThat(e -> e.eventType().equals("ContentPageAttachmentAdded")), any());
    }

    @Test
    void add_attachment_rejects_unknown_page_and_bad_format() {
        when(repository.findBySlug("nope")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.add("nope", "f.pdf", PDF, new byte[]{1}, ACTOR))
                .isInstanceOf(DomainException.class);

        when(repository.findBySlug("faq"))
                .thenReturn(Optional.of(new ContentPage("faq", "ЧЗВ", "тяло", Instant.EPOCH, "система")));
        assertThatThrownBy(() -> service.add("faq", "evil.exe", "application/x-msdownload", new byte[]{1}, ACTOR))
                .isInstanceOf(DomainException.class);
        verifyNoInteractions(journal);
    }

    @Test
    void remove_attachment_checks_slug_ownership_and_journals() {
        UUID id = UUID.randomUUID();
        when(attachmentRepository.findById(id)).thenReturn(Optional.of(new ContentPageAttachment(
                id, "faq", "f.pdf", PDF, 3, new byte[]{1, 2, 3}, Instant.EPOCH, "система")));

        service.remove("faq", id, ACTOR);
        verify(attachmentRepository).deleteById(id);
        verify(journal).append(argThat(e -> e.eventType().equals("ContentPageAttachmentRemoved")), any());

        // друг slug → отказ, без триене
        assertThatThrownBy(() -> service.remove("cookies", id, ACTOR)).isInstanceOf(DomainException.class);
    }

    @Test
    void download_only_returns_attachment_belonging_to_the_slug() {
        UUID id = UUID.randomUUID();
        when(attachmentRepository.findById(id)).thenReturn(Optional.of(new ContentPageAttachment(
                id, "faq", "f.pdf", PDF, 3, new byte[]{1, 2, 3}, Instant.EPOCH, "система")));

        assertThat(service.download("faq", id)).isPresent();
        assertThat(service.download("guidelines", id)).isEmpty();
    }
}
