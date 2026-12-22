package bg.bulnao.trbg.m10.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m10.domain.NotificationTemplate;
import bg.bulnao.trbg.m10.domain.event.TemplateUpdated;
import bg.bulnao.trbg.m10.port.in.ManageNotificationTemplates;
import bg.bulnao.trbg.m10.port.out.NotificationTemplateRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Управлява шаблоните на съобщенията. Текущата версия е в проекцията;
 * предходните версии остават достъпни в журнала на М12 (всяка редакция
 * журнализира {@code TemplateUpdated} с пълния текст на новата версия).
 * Шаблоните се създават само с миграция — тук само нова версия на съществуващ.
 */
@Service
public class NotificationTemplateService implements ManageNotificationTemplates {

    private final NotificationTemplateRepository repository;
    private final AppendJournalEntry journal;

    public NotificationTemplateService(NotificationTemplateRepository repository, AppendJournalEntry journal) {
        this.repository = repository;
        this.journal = journal;
    }

    @Override
    @Transactional
    public NotificationTemplate update(String code, String subjectTemplate, String bodyTemplate, Actor actor) {
        NotificationTemplate template = repository.findByCode(code)
                .orElseThrow(() -> new DomainException("Няма шаблон за съобщение с код " + code))
                .nextVersion(subjectTemplate, bodyTemplate);
        repository.save(template);

        // Синтетичен aggregateId, детерминиран от кода на шаблона — шаблоните не са партиди на М01,
        // но журналът изисква ненулев aggregateId за всяко събитие.
        RegistryIdentifier aggregateId = RegistryIdentifier.of(UUID.nameUUIDFromBytes(("notification-template:" + code).getBytes()));
        var event = new TemplateUpdated(UUID.randomUUID(), aggregateId, Instant.now(), actor, code, template.version());
        journal.append(event, PayloadJson.serialize(template));
        return template;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<NotificationTemplate> findByCode(String code) {
        return repository.findByCode(code);
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationTemplate> findAll() {
        return repository.findAll();
    }
}
