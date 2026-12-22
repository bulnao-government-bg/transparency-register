package bg.bulnao.trbg.m01.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.DraftActReference;
import bg.bulnao.trbg.m01.domain.EntryType;
import bg.bulnao.trbg.m01.domain.Particulars;
import bg.bulnao.trbg.m01.domain.Principal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubmitRegistration {

    RegistryIdentifier submit(EntryType entryType, Particulars particulars, Optional<Principal> principal,
                               List<String> policyAreas, List<String> areaOfInterest,
                               List<DraftActReference> draftActs, UUID accountId, Actor actor);
}
