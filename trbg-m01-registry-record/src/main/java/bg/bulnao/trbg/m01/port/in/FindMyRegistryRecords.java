package bg.bulnao.trbg.m01.port.in;

import bg.bulnao.trbg.m01.domain.RegistryRecord;

import java.util.List;
import java.util.UUID;

/** Справка "Моите регистрации" — партиди, достъпни за текущия акаунт: или accountId
 * собственост (М08), или самоличностно съвпадение (Самоличност за ФЛ / представител за
 * ЮЛ) — виж docs/superpowers/specs/2026-08-20-identity-based-registry-access-design.md. */
public interface FindMyRegistryRecords {

    List<RegistryRecord> findAccessibleBy(UUID accountId, String personIdentifier);
}
