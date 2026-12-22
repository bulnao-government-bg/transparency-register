package bg.bulnao.trbg.backoffice;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m08.adapter.in.security.JwtService;
import bg.bulnao.trbg.m08.adapter.in.security.TrbgUserDetails;
import bg.bulnao.trbg.m08.adapter.in.web.LoginResponse;
import bg.bulnao.trbg.m08.application.UserAccountService;
import bg.bulnao.trbg.m10.port.out.EmailSenderPort;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletRequestWrapper;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;

/**
 * Авариен служебен достъп, когато КЕП инфраструктурата е недостъпна (изтекъл CA
 * bundle, паднал OCSP) — виж {@code docs/backoffice-cert-auth.md} § 2.5 и ADR-0003 (Q20).
 *
 * <ul>
 *   <li>Достъпен САМО от loopback — изисква shell/тунел до машината.</li>
 *   <li>Изисква {@code trbg.break-glass.token} (env); празен → изключен (404).</li>
 *   <li>Издава 30-мин {@code ADMINISTRATOR} токен за предварително зададен акаунт.</li>
 *   <li>Всяко използване → WARN лог + е-мейл аларма.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/auth")
class BreakGlassController {

    private static final Logger log = LoggerFactory.getLogger(BreakGlassController.class);

    private final UserAccountService userAccountService;
    private final JwtService jwtService;
    private final EmailSenderPort emailSender;
    private final String breakGlassToken;
    private final String adminUsername;
    private final String alertTo;

    BreakGlassController(UserAccountService userAccountService, JwtService jwtService, EmailSenderPort emailSender,
                         @Value("${trbg.break-glass.token:}") String breakGlassToken,
                         @Value("${trbg.break-glass.admin-username:}") String adminUsername,
                         @Value("${trbg.break-glass.alert-to:}") String alertTo) {
        this.userAccountService = userAccountService;
        this.jwtService = jwtService;
        this.emailSender = emailSender;
        this.breakGlassToken = breakGlassToken == null ? "" : breakGlassToken.trim();
        this.adminUsername = adminUsername == null ? "" : adminUsername.trim();
        this.alertTo = alertTo == null ? "" : alertTo.trim();
    }

    @PostMapping("/break-glass")
    LoginResponse breakGlass(HttpServletRequest request, @RequestBody(required = false) Request body) {
        if (breakGlassToken.isEmpty() || adminUsername.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Аварийният достъп не е конфигуриран.");
        }
        String peer = socketPeer(request);
        if (!isLoopback(peer)) {
            log.warn("BREAK-GLASS отказан — заявка не от loopback ({})", peer);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Аварийният достъп е само от самата машина.");
        }
        if (body == null || !constantTimeEquals(body.token(), breakGlassToken)) {
            log.warn("BREAK-GLASS отказан — невалиден токен (loopback)");
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Невалиден авариен токен.");
        }

        TrbgUserDetails admin = loadAdmin();
        String token = jwtService.issueBackOffice(admin.accountId(), admin.getUsername(), admin.role().name());
        alert(admin.getUsername());
        return new LoginResponse(token, admin.getUsername(), admin.role().name(),
                admin.authorityBodyCode(), admin.fullName());
    }

    private TrbgUserDetails loadAdmin() {
        try {
            if (userAccountService.loadUserByUsername(adminUsername) instanceof TrbgUserDetails details
                    && details.role() == Actor.Role.ADMINISTRATOR && details.isEnabled()) {
                return details;
            }
        } catch (UsernameNotFoundException ignored) {
            // пада на грешката по-долу
        }
        log.error("BREAK-GLASS: конфигурираният акаунт '{}' не е активен ADMINISTRATOR", adminUsername);
        throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Аварийният достъп е конфигуриран грешно.");
    }

    private void alert(String username) {
        String message = "Активиран е авариен служебен достъп (break-glass) за акаунт '%s' в %s. "
                .formatted(username, Instant.now())
                + "Ако това не сте вие — ротирайте trbg.break-glass.token незабавно.";
        log.warn("BREAK-GLASS ИЗПОЛЗВАН: {}", message);
        if (!alertTo.isEmpty()) {
            try {
                emailSender.send(alertTo, "[TRBg] Активиран авариен достъп (break-glass)", message);
            } catch (RuntimeException e) {
                log.error("BREAK-GLASS: неуспешна е-мейл аларма до {}", alertTo, e);
            }
        }
    }

    /** Истинският socket peer: ForwardedHeaderFilter (forward-headers-strategy: framework) обвива
     * заявката и подменя {@code getRemoteAddr()} с клиентския {@code X-Forwarded-For}, затова
     * адресът се чете от най-вътрешната, необвита заявка — независимо от реда на филтрите. */
    private static String socketPeer(ServletRequest request) {
        while (request instanceof ServletRequestWrapper wrapper) {
            request = wrapper.getRequest();
        }
        return request.getRemoteAddr();
    }

    private static boolean isLoopback(String remoteAddr) {
        try {
            return InetAddress.getByName(remoteAddr).isLoopbackAddress();
        } catch (UnknownHostException e) {
            return false;
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null) {
            return false;
        }
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    record Request(String token) {
    }
}
