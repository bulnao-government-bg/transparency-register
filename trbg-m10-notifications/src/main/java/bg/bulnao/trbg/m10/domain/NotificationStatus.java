package bg.bulnao.trbg.m10.domain;

/** Резултат от опит за доставка. FAILED не спира операцията, предизвикала уведомлението. */
public enum NotificationStatus {
    /** EMAIL, записан в транзакцията на операцията, но още недоставен — доставката е
     * асинхронна, след commit ({@code NotificationDeliveryService}). Останал PENDING след
     * рестарт = изгубена доставка (опашката е в паметта). */
    PENDING,
    SENT,
    FAILED,
    /** Read-path fallback за вече премахнато/преименувано име в персистирани данни —
     * огледално на {@code Actor.Role.UNKNOWN}. Никога не се присвоява на нов запис. */
    UNKNOWN;

    public static NotificationStatus parse(String name) {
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
