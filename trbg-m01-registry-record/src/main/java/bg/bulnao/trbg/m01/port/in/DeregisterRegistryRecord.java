package bg.bulnao.trbg.m01.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

public interface DeregisterRegistryRecord {

    /** Заличаване по заявление на РИ (чл. 8, ал. 1 от Наредбата). */
    void deregisterByRequest(RegistryIdentifier id, Actor actor);

    /** Служебно заличаване (чл. 8, ал. 2–3 от Наредбата). */
    void deregisterOfficially(RegistryIdentifier id, String reason, Actor actor);
}
