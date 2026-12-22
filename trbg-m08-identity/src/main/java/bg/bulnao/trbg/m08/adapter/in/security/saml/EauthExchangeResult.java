package bg.bulnao.trbg.m08.adapter.in.security.saml;

import bg.bulnao.trbg.m08.adapter.in.web.LoginResponse;

/**
 * Какво получава SPA-то при размяна на еднократния код след ACS: влиза ({@code LOGGED_IN}, носи JWT) или
 * самоличността е доказана, но няма акаунт ({@code NEEDS_SIGNUP}, носи signup ticket — виж
 * {@link EauthSignupTicketStore}). Сървърът решава кое, не клиентът.
 */
public record EauthExchangeResult(Status status, LoginResponse login, String signupTicket) {

    public enum Status { LOGGED_IN, NEEDS_SIGNUP }

    public static EauthExchangeResult loggedIn(LoginResponse login) {
        return new EauthExchangeResult(Status.LOGGED_IN, login, null);
    }

    public static EauthExchangeResult needsSignup(String signupTicket) {
        return new EauthExchangeResult(Status.NEEDS_SIGNUP, null, signupTicket);
    }
}
