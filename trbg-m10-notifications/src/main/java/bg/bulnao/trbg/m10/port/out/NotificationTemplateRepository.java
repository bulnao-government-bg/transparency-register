package bg.bulnao.trbg.m10.port.out;

import bg.bulnao.trbg.m10.domain.NotificationTemplate;

import java.util.List;
import java.util.Optional;

public interface NotificationTemplateRepository {

    void save(NotificationTemplate template);

    Optional<NotificationTemplate> findByCode(String code);

    /** Всички, подредени по код. */
    List<NotificationTemplate> findAll();
}
