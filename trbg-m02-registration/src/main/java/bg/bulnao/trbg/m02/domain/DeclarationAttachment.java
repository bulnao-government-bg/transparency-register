package bg.bulnao.trbg.m02.domain;

import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.util.Objects;
import java.util.Optional;

/** Допълнителен документ, приложен към подаването на декларация. */
public record DeclarationAttachment(RegistryIdentifier id, Optional<String> description, byte[] document) {

    public DeclarationAttachment {
        Objects.requireNonNull(id, "id");
        description = description == null ? Optional.empty() : description;
        Objects.requireNonNull(document, "document");
    }
}
