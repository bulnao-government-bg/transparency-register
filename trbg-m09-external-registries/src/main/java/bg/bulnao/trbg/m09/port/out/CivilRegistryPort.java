package bg.bulnao.trbg.m09.port.out;

import bg.bulnao.trbg.m09.domain.CivilRegistryRecord;
import bg.bulnao.trbg.m09.domain.LookupContext;

import java.util.Optional;

/**
 * RegiX адаптер за ЕСГРАОН (ГД ГРАО) — една справка връща и имената, и
 * гражданското състояние на физическото лице по ЕГН.
 */
public interface CivilRegistryPort {

    Optional<CivilRegistryRecord> lookup(String nationalId, LookupContext context);
}
