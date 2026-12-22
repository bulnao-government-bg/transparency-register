package bg.bulnao.trbg.m08.domain;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Потребител за вход — от версия с eAuth-базиран вход (виж
 * {@link bg.bulnao.trbg.m08.port.out.IdentityProviderPort}) входът минава само
 * през ЕГН/ЛНЧ ({@code personIdentifier}), не през {@code username}/парола.
 * {@code username} остава заради схемата (NOT NULL колона от по-стар модел) —
 * при създаване на нов потребител се задава равен на {@code personIdentifier}
 * (колоната {@code password_hash} е премахната с V59). Свързва се с извършителя
 * ({@link Actor.Person}) в журнала чрез {@code username} като идентификатор.
 */
public final class UserAccount {

    /** Ролите, за които е позволена публична самостоятелна регистрация (без одобрение). */
    public static final Set<Actor.Role> SELF_SIGNUP_ROLES = EnumSet.of(
            Actor.Role.INTEREST_REPRESENTATIVE, Actor.Role.LEGAL_REPRESENTATIVE,
            Actor.Role.AUTHORIZED_PERSON);

    /**
     * Ролите, за които е позволена публична заявка, но потребителят остава
     * {@link RegistrationStatus#PENDING_APPROVAL} (и {@code active=false}) до
     * одобрение от системния {@code ADMINISTRATOR} (виж
     * {@code UserAdminController}, back-office-only). Заявителят става
     * "Администратор на институция по чл. 5" едва след одобрение и след това
     * може да управлява потребители, скоупнати само за собствената си
     * институция ({@link #authorityBodyCode()}).
     */
    public static final Set<Actor.Role> APPROVAL_REQUIRED_SIGNUP_ROLES = EnumSet.of(Actor.Role.INSTITUTION_ADMIN);

    /**
     * Вътрешните (back-office) роли на Сметната палата. Влизат САМО с квалифициран
     * електронен подпис (клиентски сертификат на nginx), не през eAuth — виж
     * {@code docs/adr/ADR-0003-auth-planes.md} и {@code CertAuthController}.
     * Огледално на {@code SecurityConfig.INTERNAL_ROLES} в trbg-app.
     */
    public static final Set<Actor.Role> INTERNAL_ROLES = EnumSet.of(
            Actor.Role.AUDIT_OFFICE_OFFICIAL, Actor.Role.ADMINISTRATOR);

    private final UUID id;
    private final String username;
    private final Actor.Role role;
    private final String personIdentifier;
    private final String fullName;
    private final boolean active;
    private final Instant createdAt;
    private final String authorityBodyCode;
    private final RegistrationStatus registrationStatus;
    private final byte[] authorizationOrderDocument;
    private final String rejectionReason;
    private final String email;

    private UserAccount(UUID id, String username, Actor.Role role, String personIdentifier,
                         String fullName, boolean active, Instant createdAt, String authorityBodyCode,
                         RegistrationStatus registrationStatus, byte[] authorizationOrderDocument,
                         String rejectionReason, String email) {
        this.id = Objects.requireNonNull(id, "id");
        this.username = Objects.requireNonNull(username, "username");
        this.role = Objects.requireNonNull(role, "role");
        this.personIdentifier = personIdentifier;
        this.fullName = Objects.requireNonNull(fullName, "fullName");
        this.active = active;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.authorityBodyCode = authorityBodyCode;
        this.registrationStatus = Objects.requireNonNull(registrationStatus, "registrationStatus");
        this.authorizationOrderDocument = authorizationOrderDocument;
        this.rejectionReason = rejectionReason;
        this.email = email;
    }

    /**
     * Публична самостоятелна регистрация (чл. 5, ал. 7 от Наредбата — самò външните роли, веднага активни,
     * без обвързаност с орган по чл. 5).
     */
    public static UserAccount signUp(String username, Actor.Role role,
                                      String personIdentifier, String fullName) {
        if (!SELF_SIGNUP_ROLES.contains(role)) {
            throw new DomainException("Ролята " + role + " не е достъпна за самостоятелна регистрация.");
        }
        return new UserAccount(UUID.randomUUID(), username, role, personIdentifier, fullName,
                true, Instant.now(), null, RegistrationStatus.ACTIVE, null, null, null);
    }

    /**
     * Публична заявка за роля от {@link #APPROVAL_REQUIRED_SIGNUP_ROLES} — потребителят се
     * създава веднага НЕактивна ({@code active=false}) и в статус
     * {@link RegistrationStatus#PENDING_APPROVAL}; чака решение на системния Администратор
     * ({@code UserAccount#approve()}/{@code #reject()}). {@code authorizationOrderDocument}
     * (по избор) е сканираната заповед за упълномощаване от органа по чл. 5, приложена от
     * заявителя — пазена, за да може одобряващият Администратор реално да я прегледа преди
     * решение (за разлика от декларацията при "Вписване в регистъра", тук няма отделен
     * подпис-валидиращ поток, файлът Е доказателството). {@code email} е задължителен —
     * единственият канал за уведомяване на заявителя при отказ (акаунтът е
     * {@code active=false} до одобрение, не може да логне и да види in-app известията).
     */
    public static UserAccount requestApproval(String username, Actor.Role role,
                                                String personIdentifier, String fullName, String authorityBodyCode,
                                                byte[] authorizationOrderDocument, String email) {
        if (!APPROVAL_REQUIRED_SIGNUP_ROLES.contains(role)) {
            throw new DomainException("Ролята " + role + " не изисква одобрение за регистрация.");
        }
        Objects.requireNonNull(authorityBodyCode, "authorityBodyCode е задължителен за заявка за " + role);
        if (email == null || email.isBlank()) {
            throw new DomainException("Е-пощата е задължителна за заявка за " + role + ".");
        }
        return new UserAccount(UUID.randomUUID(), username, role, personIdentifier, fullName,
                false, Instant.now(), authorityBodyCode, RegistrationStatus.PENDING_APPROVAL,
                authorizationOrderDocument, null, email);
    }

    /** Служебно създаване от администратор (за AUDIT_OFFICE_OFFICIAL/ADMINISTRATOR или seed данни). */
    public static UserAccount provision(String username, Actor.Role role,
                                         String personIdentifier, String fullName) {
        return new UserAccount(UUID.randomUUID(), username, role, personIdentifier, fullName,
                true, Instant.now(), null, RegistrationStatus.ACTIVE, null, null, null);
    }

    /**
     * Служебно създаване от {@code INSTITUTION_ADMIN} на {@code CALENDAR_USER}
     * за СОБСТВЕНАТА му институция (виж {@code ManageInstitutionUsers}) —
     * веднага активна, скоупната институция е зададена изрично от повикващия
     * слой (проверена собственост), не по избор на клиента.
     */
    public static UserAccount provisionForAuthorityBody(String username, Actor.Role role,
                                                          String personIdentifier, String fullName,
                                                          String authorityBodyCode) {
        return new UserAccount(UUID.randomUUID(), username, role, personIdentifier, fullName,
                true, Instant.now(), Objects.requireNonNull(authorityBodyCode, "authorityBodyCode"),
                RegistrationStatus.ACTIVE, null, null, null);
    }

    public static UserAccount restore(UUID id, String username, Actor.Role role,
                                       String personIdentifier, String fullName, boolean active, Instant createdAt,
                                       String authorityBodyCode, RegistrationStatus registrationStatus,
                                       byte[] authorizationOrderDocument, String rejectionReason, String email) {
        return new UserAccount(id, username, role, personIdentifier, fullName, active, createdAt,
                authorityBodyCode, registrationStatus, authorizationOrderDocument, rejectionReason, email);
    }

    /** Одобрение на заявка (само {@link RegistrationStatus#PENDING_APPROVAL}) — активира потребителя. */
    public UserAccount approved() {
        if (registrationStatus != RegistrationStatus.PENDING_APPROVAL) {
            throw new DomainException("Само чакаща одобрение заявка може да бъде одобрена (текущ статус: "
                    + registrationStatus + ").");
        }
        return new UserAccount(id, username, role, personIdentifier, fullName, true, createdAt,
                authorityBodyCode, RegistrationStatus.ACTIVE, authorizationOrderDocument, null, email);
    }

    /** Отказ на заявка (само {@link RegistrationStatus#PENDING_APPROVAL}) — потребителят остава неактивен.
     * {@code reason} е задължителен — вижда се от заявителя (известие) и в одитния журнал. */
    public UserAccount rejected(String reason) {
        if (registrationStatus != RegistrationStatus.PENDING_APPROVAL) {
            throw new DomainException("Само чакаща одобрение заявка може да бъде отказана (текущ статус: "
                    + registrationStatus + ").");
        }
        if (reason == null || reason.isBlank()) {
            throw new DomainException("Мотивите за отказ са задължителни.");
        }
        return new UserAccount(id, username, role, personIdentifier, fullName, false, createdAt,
                authorityBodyCode, RegistrationStatus.REJECTED, authorizationOrderDocument, reason, email);
    }

    /** Служебно (де)активиране — не променя {@link #registrationStatus()}. Активиране само на одобрен акаунт:
     * чакаща или отхвърлена заявка минава единствено през {@link #approved()} / нова регистрация. */
    public UserAccount withActive(boolean newActive) {
        if (newActive && registrationStatus != RegistrationStatus.ACTIVE) {
            throw new DomainException("Само одобрен акаунт може да бъде активиран (текущ статус: "
                    + registrationStatus + ").");
        }
        return new UserAccount(id, username, role, personIdentifier, fullName, newActive, createdAt,
                authorityBodyCode, registrationStatus, authorizationOrderDocument, rejectionReason, email);
    }

    /**
     * Редакция на имена/ЕГН-ЛНЧ на вече съществуващ потребител — само за
     * {@code CALENDAR_USER}, извиквано от институционалния админ на
     * собствената му институция (виж {@code ManageInstitutionUsers}).
     */
    public UserAccount withDetails(String newFullName, String newPersonIdentifier) {
        return new UserAccount(id, username, role, newPersonIdentifier,
                Objects.requireNonNull(newFullName, "fullName"), active, createdAt, authorityBodyCode,
                registrationStatus, authorizationOrderDocument, rejectionReason, email);
    }

    /**
     * Служебна редакция от системния Администратор — имена/роля/институция.
     * НЕ променя {@code personIdentifier} (ЕГН/ЛНЧ е login ключът, виж класовия javadoc) —
     * нарочно изключено от редакцията, за да не се "открадне" чужда самоличност.
     */
    public UserAccount withAdminEdit(String newFullName, Actor.Role newRole, String newAuthorityBodyCode) {
        return new UserAccount(id, username, Objects.requireNonNull(newRole, "role"), personIdentifier,
                Objects.requireNonNull(newFullName, "fullName"), active, createdAt, newAuthorityBodyCode,
                registrationStatus, authorizationOrderDocument, rejectionReason, email);
    }

    public UUID id() { return id; }
    public String username() { return username; }
    public Actor.Role role() { return role; }
    public String personIdentifier() { return personIdentifier; }
    public String fullName() { return fullName; }
    public boolean active() { return active; }
    public Instant createdAt() { return createdAt; }
    public String authorityBodyCode() { return authorityBodyCode; }
    public RegistrationStatus registrationStatus() { return registrationStatus; }
    public Optional<byte[]> authorizationOrderDocument() { return Optional.ofNullable(authorizationOrderDocument); }
    public Optional<String> rejectionReason() { return Optional.ofNullable(rejectionReason); }
    public Optional<String> email() { return Optional.ofNullable(email); }

    /** Извършителят за журнала на действията, направени от този потребител. */
    public Actor.Person asActor() {
        return new Actor.Person(username, role);
    }
}
