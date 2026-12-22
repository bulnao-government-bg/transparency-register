package bg.bulnao.trbg.m08.adapter.in.security;

import bg.bulnao.trbg.kernel.DomainException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Достъп до текущия автентикиран партньорски клиент (орган по чл. 5) от Spring Security контекста. */
public final class CurrentPartner {

    private CurrentPartner() {
    }

    public static PartnerPrincipal require() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof PartnerPrincipal principal)) {
            throw new DomainException("Няма автентикирана партньорска сесия за текущото действие.");
        }
        return principal;
    }
}
