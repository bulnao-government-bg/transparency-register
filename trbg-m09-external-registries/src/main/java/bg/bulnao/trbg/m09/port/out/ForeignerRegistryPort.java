package bg.bulnao.trbg.m09.port.out;

import bg.bulnao.trbg.m09.domain.ForeignerRegistryRecord;
import bg.bulnao.trbg.m09.domain.LookupContext;

import java.util.Optional;

/**
 * RegiX адаптер за Единния регистър на чужденците (МВР) — една справка връща
 * имената и гражданското състояние на чужденеца по ЛНЧ.
 */
public interface ForeignerRegistryPort {

    Optional<ForeignerRegistryRecord> lookup(String foreignerId, LookupContext context);
}
