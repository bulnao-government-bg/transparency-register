package bg.bulnao.trbg.m02.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.util.List;
import java.util.UUID;

/** Кой може да подпише декларация за партидата и какво е изискването (текст над таблицата в UI). */
public interface GetSigningRequirement {

    Requirement get(RegistryIdentifier id, UUID currentAccountId, String currentPersonIdentifier, Actor actor);

    record Requirement(List<Signer> signers, String hint) {
    }

    record Signer(String identifier, String identifierType, String fullName) {
    }
}
