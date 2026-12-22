package bg.bulnao.trbg.m09.domain;

/**
 * Начин на управление/представляване по ТР ({@code 00080}/{@code 00110}): {@code JOINTLY} — заедно,
 * {@code SEVERALLY} — поотделно (стига един), {@code OTHER} — друг начин, {@code UNKNOWN} —
 * липсва или не е разпознат във вписването.
 */
public enum RepresentationMode {
    JOINTLY, SEVERALLY, OTHER, UNKNOWN
}
