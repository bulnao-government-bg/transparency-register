package bg.bulnao.trbg.m08.adapter.in.web;

import bg.bulnao.trbg.m08.adapter.in.security.JwtService;
import bg.bulnao.trbg.m08.port.in.AuthenticatePartnerClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * OAuth2 client-credentials token endpoint за партньорския API — виж
 * {@code docs/partner-api.md}. Приема {@code Authorization: Basic base64(client_id:client_secret)},
 * връща кратък Bearer токен. Публичен в партньорския SecurityFilterChain (самата
 * автентикация е тук, в тялото).
 */
@RestController
@RequestMapping("/api/v1/partner")
class PartnerTokenController {

    private final AuthenticatePartnerClient authenticatePartnerClient;
    private final JwtService jwtService;

    PartnerTokenController(AuthenticatePartnerClient authenticatePartnerClient, JwtService jwtService) {
        this.authenticatePartnerClient = authenticatePartnerClient;
        this.jwtService = jwtService;
    }

    @PostMapping("/token")
    ResponseEntity<TokenResponse> token(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        String[] credentials = decodeBasic(authorization);
        String authorityBodyCode = authenticatePartnerClient.authenticate(credentials[0], credentials[1])
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Невалиден client_id или client_secret, или деактивиран клиент."));
        String token = jwtService.issueClientToken(credentials[0], authorityBodyCode);
        return ResponseEntity.ok(new TokenResponse(token, "Bearer", jwtService.clientTokenTtlSeconds()));
    }

    private static String[] decodeBasic(String authorization) {
        if (authorization == null || !authorization.startsWith("Basic ")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Липсва Basic автентикация.");
        }
        String decoded;
        try {
            decoded = new String(Base64.getDecoder().decode(authorization.substring("Basic ".length())),
                    StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Невалиден Basic хедър.");
        }
        int sep = decoded.indexOf(':');
        if (sep < 1) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Очаква се client_id:client_secret.");
        }
        return new String[] {decoded.substring(0, sep), decoded.substring(sep + 1)};
    }

    record TokenResponse(String access_token, String token_type, long expires_in) {
    }
}
