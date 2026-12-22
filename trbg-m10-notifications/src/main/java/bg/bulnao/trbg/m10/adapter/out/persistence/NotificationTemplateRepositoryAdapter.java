package bg.bulnao.trbg.m10.adapter.out.persistence;

import bg.bulnao.trbg.m10.domain.NotificationTemplate;
import bg.bulnao.trbg.m10.port.out.NotificationTemplateRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

@Component
class NotificationTemplateRepositoryAdapter implements NotificationTemplateRepository {

    private final NotificationTemplateJpaRepository jpaRepository;

    NotificationTemplateRepositoryAdapter(NotificationTemplateJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public void save(NotificationTemplate template) {
        jpaRepository.save(new NotificationTemplateEntity(
                template.code(), template.version(), template.subjectTemplate(), template.bodyTemplate(),
                template.description().orElse(null), String.join(",", template.allowedParams())));
    }

    @Override
    public Optional<NotificationTemplate> findByCode(String code) {
        return jpaRepository.findById(code).map(NotificationTemplateRepositoryAdapter::toDomain);
    }

    @Override
    public List<NotificationTemplate> findAll() {
        return jpaRepository.findAll(Sort.by("code")).stream().map(NotificationTemplateRepositoryAdapter::toDomain).toList();
    }

    private static NotificationTemplate toDomain(NotificationTemplateEntity e) {
        List<String> params = e.getAllowedParams() == null || e.getAllowedParams().isBlank() ? List.of()
                : Arrays.stream(e.getAllowedParams().split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        return new NotificationTemplate(e.getCode(), e.getVersion(), e.getSubjectTemplate(), e.getBodyTemplate(),
                Optional.ofNullable(e.getDescription()), params);
    }
}
