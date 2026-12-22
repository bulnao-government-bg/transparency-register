package bg.bulnao.trbg.partner;

import java.time.Instant;
import java.util.Optional;

/** Тесен изглед към {@code partner_request} за {@link PartnerIdempotency} — прави логиката тестваема без JPA. */
interface PartnerRequestStore {

    Optional<PartnerRequestEntity> find(String clientId, String idempotencyKey);

    /**
     * Вмъква „резервиран" ред (мутекс срещу едновременни първи опити).
     * @throws org.springframework.dao.DataIntegrityViolationException ако ключът вече е зает
     */
    PartnerRequestEntity reserve(String clientId, String idempotencyKey, String requestHash, String operatorReference);

    /** Допълва резервирания ред с реалния отговор. */
    void complete(PartnerRequestEntity entity, int responseStatus, String responseBody);

    /** Освобождава резервацията (действието се провали) — ключът става за преизползване. */
    void release(PartnerRequestEntity entity);

    int deleteOlderThan(Instant before);
}
