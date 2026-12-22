package bg.bulnao.trbg.m10.domain;

/** Канал на изходящото съобщение (раздел 4.10 от архитектурния документ). */
public enum NotificationChannel {
    /** Вътрешна пощенска кутия на профила — основен канал по чл. 7, ал. 2-3 от Наредбата. */
    INTERNAL_INBOX,
    EMAIL,
    /** Read-path fallback за вече премахнато/преименувано име в персистирани данни —
     * огледално на {@code Actor.Role.UNKNOWN} (виж CLAUDE.md за инцидента, който този
     * паттърн предотвратява). Никога не се присвоява на нов запис. */
    UNKNOWN;

    public static NotificationChannel parse(String name) {
        if (name == null) {
            return UNKNOWN;
        }
        try {
            return valueOf(name);
        } catch (IllegalArgumentException e) {
            return UNKNOWN;
        }
    }
}
