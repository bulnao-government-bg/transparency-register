package bg.bulnao.trbg.m01.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.DraftActReference;

import java.util.List;

/** Self-service добавяне на нови проекти на актове по чл. 3, ал. 1 ЗППИ към вписана партида. */
public interface AddDraftActs {

    void addDraftActs(RegistryIdentifier id, List<DraftActReference> newDraftActs, Actor actor);
}
