package bg.bulnao.trbg.m09.domain;

import java.time.Instant;

/**
 * Технически лог на едно SOAP извикване към RegiX — отделен от М12
 * (правния, hash-верижен одитен журнал по чл. 12, ал. 2 ЗППИ). Тук е за
 * диагностика/наблюдение: коя операция, колко е отнела, какъв HTTP статус и
 * изход. Суровото XML на заявка/отговор се пази само когато е изрично
 * поискано ({@code trbg.regix.log-raw-xml=true}) — носи лични данни.
 *
 * @param outcome  {@code SUCCESS}/{@code NOT_FOUND}/{@code HAS_ERROR}/{@code ACCESS_DENIED}/{@code UNAVAILABLE}
 */
public record RegixCallLogEntry(String operation, Instant startedAt, long durationMs, Integer httpStatus,
                                 String outcome, String errorMessage, String serviceUri, String maskedIdentifier,
                                 String rawRequest, String rawResponse) {
}
