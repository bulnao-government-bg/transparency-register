package bg.bulnao.trbg.kernel;

import java.util.Objects;

/**
 * Извършител на действие в Системата — лице или информационна система.
 * Присъства във всеки журнален запис (чл. 12, ал. 4 НОИИСРЕАУ: "момент, извършител, контекст").
 */
public sealed interface Actor {

    record Person(String identifier, Role role) implements Actor {
        public Person {
            Objects.requireNonNull(identifier, "identifier");
            Objects.requireNonNull(role, "role");
        }
    }

    record AutomatedSystem(String name) implements Actor {
        public AutomatedSystem {
            Objects.requireNonNull(name, "name");
        }

        public static final AutomatedSystem TRBG = new AutomatedSystem("trbg-system");
    }

    /**
     * Информационна система на орган/лице по чл. 5 от ЗППИ, действаща през партньорския
     * API (OAuth2 client-credentials) — вж. {@code docs/adr/ADR-0003-auth-planes.md}.
     * Правният автор на действието е самата институция ({@code authorityBodyCode}), не
     * конкретно физическо лице, затова тук няма ЕГН. {@code operatorReference} е
     * непрозрачна референция, която партньорът по избор подава за собствения си одит
     * (кой негов служител е инициирал действието); Системата не я валидира и не я
     * показва публично.
     */
    record InstitutionSystem(String authorityBodyCode, String operatorReference) implements Actor {
        public InstitutionSystem {
            Objects.requireNonNull(authorityBodyCode, "authorityBodyCode");
        }

        public InstitutionSystem(String authorityBodyCode) {
            this(authorityBodyCode, null);
        }
    }

    /** Ролеви модел по раздел 4.8 (М08) от архитектурната спецификация. */
    enum Role {
        INTEREST_REPRESENTATIVE,
        LEGAL_REPRESENTATIVE,
        AUTHORIZED_PERSON,
        /** Одобрява се от {@code ADMINISTRATOR}; управлява потребители, скоупнати само за собствената институция по чл. 5 (виж M08 UserAdminController). */
        INSTITUTION_ADMIN,
        /** Създава се САМО от одобрен {@code INSTITUTION_ADMIN} на собствената му институция (виж M08 InstitutionUserController) — без self-signup. Управлява срещи (М04) за тази институция. */
        CALENDAR_USER,
        AUDIT_OFFICE_OFFICIAL,
        ADMINISTRATOR,
        /**
         * Плейсхолдър за роля, вече премахната от системата (напр. {@code ART5_BODY_AUTHORIZED_PERSON},
         * премахната 2026-08-19), но все още срещана в исторически данни — journal_entry (append-only,
         * никога не се пренаписва) и потенциално стари user_account редове. НИКОГА не се присвоява на
         * нов потребител ({@link #parse(String)} е единственият начин да се стигне до тази стойност) —
         * само за да не гърми реконструкцията на стари записи с {@link IllegalArgumentException},
         * когато {@code valueOf(...)} вече не разпознава името им.
         */
        UNKNOWN;

        /** Като {@link #valueOf(String)}, но връща {@link #UNKNOWN} вместо да хвърля за
         * вече премахнато или липсващо (null) име на роля. */
        public static Role parse(String name) {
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
}
