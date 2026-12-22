package bg.bulnao.trbg.m06.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.m06.domain.ContentPage;
import bg.bulnao.trbg.m06.domain.ContentPageAttachment;
import bg.bulnao.trbg.m06.domain.ContentPageAttachmentInfo;
import bg.bulnao.trbg.m06.domain.event.ContentPageAttachmentAdded;
import bg.bulnao.trbg.m06.domain.event.ContentPageAttachmentRemoved;
import bg.bulnao.trbg.m06.domain.event.ContentPageEdited;
import bg.bulnao.trbg.m06.port.in.EditContentPage;
import bg.bulnao.trbg.m06.port.in.ManageContentPageAttachments;
import bg.bulnao.trbg.m06.port.in.ReadContentPage;
import bg.bulnao.trbg.m06.port.out.ContentPageAttachmentRepository;
import bg.bulnao.trbg.m06.port.out.ContentPageRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Информационни страници: публично четене + редакция и прикачени файлове от back-office, журнализирани през М12. */
@Service
public class ContentPageService implements ReadContentPage, EditContentPage, ManageContentPageAttachments {

    private final ContentPageRepository repository;
    private final ContentPageAttachmentRepository attachmentRepository;
    private final AppendJournalEntry journal;

    public ContentPageService(ContentPageRepository repository,
                              ContentPageAttachmentRepository attachmentRepository,
                              AppendJournalEntry journal) {
        this.repository = repository;
        this.attachmentRepository = attachmentRepository;
        this.journal = journal;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ContentPage> bySlug(String slug) {
        return repository.findBySlug(slug);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ContentPage> listAll() {
        return repository.findAll();
    }

    @Override
    @Transactional
    public ContentPage edit(String slug, String title, String bodyMarkdown, Actor actor) {
        ContentPage current = repository.findBySlug(slug)
                .orElseThrow(() -> new DomainException("Няма информационна страница с идентификатор: " + slug));

        ContentPage updated = current.edited(title, bodyMarkdown, editorName(actor), Instant.now());
        ContentPage saved = repository.save(updated);

        ContentPageEdited event = ContentPageEdited.of(slug, actor);
        journal.append(event, PayloadJson.serialize(new ContentPagePayload(slug, saved.title(), saved.bodyMarkdown())));
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ContentPageAttachmentInfo> list(String slug) {
        return attachmentRepository.findInfosBySlug(slug);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ContentPageAttachment> download(String slug, UUID attachmentId) {
        return attachmentRepository.findById(attachmentId)
                .filter(a -> a.pageSlug().equals(slug));
    }

    @Override
    @Transactional
    public ContentPageAttachmentInfo add(String slug, String fileName, String contentType, byte[] data, Actor actor) {
        repository.findBySlug(slug)
                .orElseThrow(() -> new DomainException("Няма информационна страница с идентификатор: " + slug));

        ContentPageAttachment attachment = ContentPageAttachment.create(
                slug, fileName, contentType, data, editorName(actor), Instant.now());
        ContentPageAttachment saved = attachmentRepository.save(attachment);

        journal.append(ContentPageAttachmentAdded.of(slug, saved.id(), saved.fileName(), actor),
                PayloadJson.serialize(new AttachmentPayload(slug, saved.id().toString(), saved.fileName(),
                        saved.contentType(), saved.byteSize())));
        return new ContentPageAttachmentInfo(saved.id(), saved.pageSlug(), saved.fileName(), saved.contentType(),
                saved.byteSize(), saved.uploadedAt(), saved.uploadedBy());
    }

    @Override
    @Transactional
    public void remove(String slug, UUID attachmentId, Actor actor) {
        ContentPageAttachment existing = attachmentRepository.findById(attachmentId)
                .filter(a -> a.pageSlug().equals(slug))
                .orElseThrow(() -> new DomainException("Няма такъв прикачен файл."));

        attachmentRepository.deleteById(attachmentId);
        journal.append(ContentPageAttachmentRemoved.of(slug, attachmentId, existing.fileName(), actor),
                PayloadJson.serialize(new AttachmentPayload(slug, attachmentId.toString(), existing.fileName(),
                        existing.contentType(), existing.byteSize())));
    }

    /** Journal payload за качване/триене на файл — метаданни, без байтовете. */
    private record AttachmentPayload(String slug, String attachmentId, String fileName, String contentType, long byteSize) {
    }

    private static String editorName(Actor actor) {
        return switch (actor) {
            case Actor.Person p -> p.identifier();
            case Actor.AutomatedSystem s -> s.name();
            case Actor.InstitutionSystem i -> i.authorityBodyCode();
        };
    }

    /** Journal payload — пълното ново състояние на страницата (чл. 12, ал. 3 НОИИСРЕАУ). */
    private record ContentPagePayload(String slug, String title, String bodyMarkdown) {
    }
}
