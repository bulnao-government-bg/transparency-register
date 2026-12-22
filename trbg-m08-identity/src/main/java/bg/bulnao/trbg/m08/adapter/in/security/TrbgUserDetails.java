package bg.bulnao.trbg.m08.adapter.in.security;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m08.domain.UserAccount;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;
import java.util.UUID;

/** Мост между {@link UserAccount} и Spring Security — носи и извършителя за журнала. */
public final class TrbgUserDetails implements UserDetails {

    private final UserAccount account;

    public TrbgUserDetails(UserAccount account) {
        this.account = account;
    }

    public UUID accountId() {
        return account.id();
    }

    public Actor.Role role() {
        return account.role();
    }

    /** Институцията (орган по чл. 5), към която е скоупнат потребителят — null за роли извън INSTITUTION_ADMIN/CALENDAR_USER. */
    public String authorityBodyCode() {
        return account.authorityBodyCode();
    }

    public String fullName() {
        return account.fullName();
    }

    /** ЕГН/ЛНЧ на логнатия потребител (М08 {@code UserAccount.personIdentifier}) — за
     * self-service заявки, които трябва да сравнят самоличност срещу партида (М01),
     * различно от {@link #getUsername()} (виж {@link UserAccount} javadoc: днес двете
     * съвпадат за self-signup акаунти (INTEREST_REPRESENTATIVE и др.); служебни/seed
     * акаунти може да се различават — логически са отделни полета). */
    public String personIdentifier() {
        return account.personIdentifier();
    }

    /** Извършителят за журнала на действия, направени от тази сесия. */
    public Actor.Person actor() {
        return account.asActor();
    }

    @Override
    public List<GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + account.role().name()));
    }

    @Override
    public String getPassword() {
        return null; // вход само през eAuth/КЕП — пароли няма
    }

    @Override
    public String getUsername() {
        return account.username();
    }

    @Override
    public boolean isEnabled() {
        return account.active();
    }
}
