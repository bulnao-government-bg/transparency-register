package bg.bulnao.trbg.m02.domain;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m08.domain.SignatureFormat;
import bg.bulnao.trbg.m08.domain.SignatureValidationResult;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeclarationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private static SignatureValidationResult valid() {
        return SignatureValidationResult.valid("CN=X", NOW);
    }

    private static SignatureValidationResult invalid() {
        return SignatureValidationResult.invalid("CN=X", NOW, "лош подпис");
    }

    private static DeclarationSignature signature(SignatureValidationResult result) {
        return new DeclarationSignature(RegistryIdentifier.generate(), "1234567890", "Иван Иванов",
                result, new byte[]{1});
    }

    private static Declaration declaration(SignatureValidationResult result, List<DeclarationSignature> signatures) {
        return new Declaration(RegistryIdentifier.generate(), RegistryIdentifier.generate(), "Иван Иванов",
                "1234567890", DeclarantCapacity.values()[0], SignatureFormat.values()[0], result, NOW,
                Optional.empty(), Optional.empty(), signatures, List.of());
    }

    @Test
    void accepted_only_when_all_signatures_valid() {
        assertTrue(declaration(valid(), List.of(signature(valid()), signature(valid()))).isAccepted());
        assertFalse(declaration(valid(), List.of(signature(valid()), signature(invalid()))).isAccepted());
    }

    @Test
    void not_accepted_without_signatures() {
        // нов формат: signatures е празен, но не е "стар ред" — виж legacy теста за разликата
        assertFalse(declaration(invalid(), List.of()).isAccepted());
    }

    @Test
    void legacy_declaration_without_signatures_uses_validation_result() {
        assertTrue(declaration(valid(), List.of()).isAccepted());
    }
}
