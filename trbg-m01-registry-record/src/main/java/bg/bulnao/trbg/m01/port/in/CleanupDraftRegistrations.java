package bg.bulnao.trbg.m01.port.in;

/**
 * Служебно заличаване на недовършени партиди (DRAFT — създадени, но декларацията по чл. 5,
 * ал. 7 никога не е подадена). Извиква се от нощна планирана задача
 * ({@code adapter.in.scheduler}), виж {@link bg.bulnao.trbg.m01.domain.RegistrationStatus#DRAFT}.
 */
public interface CleanupDraftRegistrations {

    /** @return броят заличени недовършени партиди в този цикъл. */
    int cleanupDrafts();
}
