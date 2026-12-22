package bg.bulnao.trbg.m09.port.out;

import bg.bulnao.trbg.m09.domain.CommercialRegisterEntry;
import bg.bulnao.trbg.m09.domain.LookupContext;

import java.util.Optional;

/**
 * RegiX адаптер за Търговския регистър/РЮЛНЦ. Реалната имплементация опитва
 * първо ТР ({@code GetActualStateV3}) и при празен отговор — регистър БУЛСТАТ
 * ({@code GetStateOfPlay}); източникът се носи в {@link CommercialRegisterEntry#source()}.
 */
public interface CommercialRegisterPort {

    Optional<CommercialRegisterEntry> lookup(String registrationCode, LookupContext context);
}
