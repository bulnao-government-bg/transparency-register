package bg.bulnao.trbg.m08.adapter.out.lookup;

import bg.bulnao.trbg.m08.domain.NaturalPersonLookup;
import bg.bulnao.trbg.m08.port.out.NaturalPersonLookupPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Dev/тестова заглушка на справка за имена по ЕГН/ЛНЧ. НЕ Е сигурна за
 * производствена употреба.
 *
 * <p>За фиксираните seed ЕГН-та (виж {@code V16__m08_seed_test_users.sql}) връща
 * реалистично изглеждащо име; за всяко друго — фиксиран generic низ, БЕЗ никаква
 * част от подадения идентификатор, за да не може {@code POST /api/v1/auth/eauth/identify}
 * (публичен) да служи като оракул за произволно ЕГН.
 *
 * <p>В production името НЕ идва от такава справка, а от claims-овете на eAuth
 * assertion-а (лицето вече е доказало самоличността си) — виж
 * {@code AuthController#identify}.
 */
@Component
// Само при trbg.eauth.mode=mock; при saml имената идват от RegiX (виж RegixNaturalPersonLookupAdapter).
@ConditionalOnProperty(name = "trbg.eauth.mode", havingValue = "mock", matchIfMissing = true)
public class MockNaturalPersonLookupAdapter implements NaturalPersonLookupPort {

    private static final Map<String, String> SEED_NAMES = Map.of(
            "9005171234", "Иван Тестов Драганов",
            "8503229879", "Мария Тестова Николова");

    @Override
    public NaturalPersonLookup lookup(String personIdentifier) {
        return NaturalPersonLookup.found(SEED_NAMES.getOrDefault(personIdentifier, "Регистриран потребител"));
    }
}
