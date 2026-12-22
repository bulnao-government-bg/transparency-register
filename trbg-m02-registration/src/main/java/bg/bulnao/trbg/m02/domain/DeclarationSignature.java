package bg.bulnao.trbg.m02.domain;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m08.domain.SignatureValidationResult;

import java.util.Objects;

/** Подписана декларация на един от подписващите (законен представител) — със собствен резултат от валидацията. */
public record DeclarationSignature(RegistryIdentifier id, String signerIdentifier, String signerFullName,
                                   SignatureValidationResult validationResult, byte[] document) {

    public DeclarationSignature {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(signerIdentifier, "signerIdentifier");
        Objects.requireNonNull(signerFullName, "signerFullName");
        Objects.requireNonNull(validationResult, "validationResult");
        Objects.requireNonNull(document, "document");
    }
}
