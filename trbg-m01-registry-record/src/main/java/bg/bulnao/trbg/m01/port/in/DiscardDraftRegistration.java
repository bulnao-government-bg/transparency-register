package bg.bulnao.trbg.m01.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

/**
 * Зарязване на собствена недовършена чернова (DRAFT — създадена, но декларацията по чл. 5,
 * ал. 7 никога не е подадена) от самия подател. За разлика от {@link CleanupDraftRegistrations}
 * (нощна служебна задача за всички DRAFT), тук подателят маха една своя конкретна чернова.
 * Черновата никога не е била публична → само се изтрива от проекцията, без журнален запис.
 */
public interface DiscardDraftRegistration {

    /** @throws bg.bulnao.trbg.kernel.DomainException ако партидата не съществува или не е DRAFT. */
    void discardDraft(RegistryIdentifier id, Actor actor);
}
