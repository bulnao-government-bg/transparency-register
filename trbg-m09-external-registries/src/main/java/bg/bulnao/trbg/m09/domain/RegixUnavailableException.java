package bg.bulnao.trbg.m09.domain;

/**
 * RegiX не е дал използваем отговор (мрежова грешка, HTTP != 200, неразбираем
 * XML, или {@code HasError=true}). Хвърля се само от {@code RegixClient} —
 * всички съществуващи потребители на портовете (М01 autofill, М03 равнение)
 * увиват в {@code ExternalRegistryService#safe(...)}, който я поглъща и
 * връща {@code UNAVAILABLE}/{@code Optional.empty()} както досега (без
 * промяна на деградирания режим). Новите {@code checkPersonAlive}/
 * {@code checkEntityAlive} я хващат изрично, за да различат „недостъпен" от
 * „намерен, но не терминален" — виж docs/regix-integration.md.
 */
public class RegixUnavailableException extends RuntimeException {

    public RegixUnavailableException(String message) {
        super(message);
    }
}
