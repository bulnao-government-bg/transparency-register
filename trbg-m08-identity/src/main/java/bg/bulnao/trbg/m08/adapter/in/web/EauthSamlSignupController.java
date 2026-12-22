package bg.bulnao.trbg.m08.adapter.in.web;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.adapter.in.security.JwtService;
import bg.bulnao.trbg.m08.adapter.in.security.saml.EauthSignupTicketStore;
import bg.bulnao.trbg.m08.adapter.in.security.saml.EauthSignupTicketStore.Ticket;
import bg.bulnao.trbg.m08.application.EauthSignupService;
import bg.bulnao.trbg.m08.application.EauthSignupService.ResolvedName;
import bg.bulnao.trbg.m08.domain.UserAccount;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Base64;

/**
 * Регистрация на потребител СЛЕД еАвт (SAML2): самоличността е доказана от еАвт и пазена на сървъра в билет
 * ({@link EauthSignupTicketStore}), който SPA-то получава при размяната на кода ({@code NEEDS_SIGNUP}). За разлика
 * от dev mock регистрацията в {@link AuthController} тук клиентът НЕ подава ЕГН/имена — иначе всеки би регистрирал
 * чужд ЕГН. Имената идват от ГРАО/МВР през RegiX (резервно от еАвт, виж {@link EauthSignupService}).
 * Билетът е вързан за {@code state} на браузъра, започнал входа.
 */
@RestController
@RequestMapping("/api/v1/auth/eauth/saml/signup")
class EauthSamlSignupController {

    private final EauthSignupTicketStore tickets;
    private final EauthSignupService signup;
    private final JwtService jwtService;

    EauthSamlSignupController(EauthSignupTicketStore tickets, EauthSignupService signup, JwtService jwtService) {
        this.tickets = tickets;
        this.signup = signup;
        this.jwtService = jwtService;
    }

    /** Показва на потребителя кой е (ЕГН от еАвт, имена от регистъра) преди да попълни формуляра. */
    @PostMapping("/identity")
    ResponseEntity<IdentityResponse> identity(@RequestBody TicketRequest request) {
        Ticket ticket = requireTicket(request.ticket(), request.state());
        return ResponseEntity.ok(new IdentityResponse(ticket.identity().personIdentifier(), resolved(ticket).fullName()));
    }

    @PostMapping("/interest-representative")
    ResponseEntity<LoginResponse> signUpInterestRepresentative(@RequestBody InterestRepresentativeRequest request) {
        if (!request.consentAccepted()) {
            throw new DomainException("Трябва да потвърдите, че сте запознати с реда за вписване.");
        }
        Ticket ticket = requireTicket(request.ticket(), request.state());
        UserAccount account = signup.signUpInterestRepresentative(ticket.identity(), resolved(ticket));
        tickets.remove(ticket.id());
        String token = jwtService.issue(account.id(), account.username(), account.role().name());
        return ResponseEntity.status(HttpStatus.CREATED).body(new LoginResponse(token, account.username(),
                account.role().name(), account.authorityBodyCode(), account.fullName()));
    }

    @PostMapping("/institution-admin")
    ResponseEntity<AccountResponse> signUpInstitutionAdmin(@RequestBody InstitutionAdminRequest request) {
        Ticket ticket = requireTicket(request.ticket(), request.state());
        byte[] document = decodeDocument(request.authorizationDocumentBase64());
        UserAccount account = signup.signUpInstitutionAdmin(ticket.identity(), resolved(ticket),
                request.authorityBodyCode(), document, request.email());
        tickets.remove(ticket.id());
        return ResponseEntity.status(HttpStatus.CREATED).body(new AccountResponse(account.id().toString(),
                account.role().name(), account.fullName(), account.registrationStatus().name()));
    }

    private Ticket requireTicket(String ticket, String state) {
        return tickets.find(ticket, state).orElseThrow(() -> new DomainException(
                "Билетът за регистрация е невалиден или изтекъл — започнете отначало от страницата за регистрация."));
    }

    /** Имената се определят веднъж на билет — едно и също е името, което потребителят вижда и което се записва. */
    private ResolvedName resolved(Ticket ticket) {
        ResolvedName name = ticket.resolved();
        if (name == null) {
            name = signup.resolveName(ticket.identity());
            ticket.resolved(name);
        }
        return name;
    }

    private static byte[] decodeDocument(String base64) {
        if (base64 == null) {
            return null;
        }
        try {
            return Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            throw new DomainException("Невалиден прикачен файл.");
        }
    }

    record TicketRequest(String ticket, String state) {
    }

    record IdentityResponse(String personIdentifier, String fullName) {
    }

    record InterestRepresentativeRequest(String ticket, String state, boolean consentAccepted) {
    }

    record InstitutionAdminRequest(String ticket, String state, String authorityBodyCode,
                                    String authorizationDocumentBase64, String email) {
    }

    record AccountResponse(String id, String role, String fullName, String registrationStatus) {
    }
}
