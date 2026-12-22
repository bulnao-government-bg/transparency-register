package bg.bulnao.trbg.m09.domain;

/**
 * Лице, вписано като представляващо/управляващо ЮЛ по данни на ТР/РЮЛНЦ или
 * БУЛСТАТ. {@code identifierType} е стойност от номенклатура TYPEID (напр.
 * {@code EGN}, {@code LNCH}); {@code role} е ролята по вписване ("Представители",
 * "Управители", "Съвет на директорите" …).
 */
public record Manager(String identifier, String identifierType, PersonName name, String role) {

    /** Чужденец без ЕГН/ЛНЧ в ТР/БУЛСТАТ: {@code identifier} е датата на раждане (ISO) или празен. */
    public static final String OTHER = "OTHER";

    /** ЕГН/ЛНЧ (по вид, без значение на регистъра) с непразен идентификатор. */
    public boolean isNationalId() {
        return identifier != null && !identifier.isBlank() && identifierType != null
                && (identifierType.equalsIgnoreCase("EGN") || identifierType.toUpperCase(java.util.Locale.ROOT).startsWith("LN"));
    }

    public boolean isForeign() {
        return OTHER.equalsIgnoreCase(identifierType);
    }
}
