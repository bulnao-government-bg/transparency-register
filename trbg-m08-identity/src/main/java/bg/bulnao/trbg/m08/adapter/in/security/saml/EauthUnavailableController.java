package bg.bulnao.trbg.m08.adapter.in.security.saml;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Стига се дотук само ако метадатата на еАвт не е заредена — иначе SAML филтърът отговаря преди контролерите. */
@RestController
@ConditionalOnExpression("'${trbg.eauth.mode:mock}'.equalsIgnoreCase('saml')")
class EauthUnavailableController {

    private final EauthProperties eauthProperties;

    EauthUnavailableController(EauthProperties eauthProperties) {
        this.eauthProperties = eauthProperties;
    }

    @GetMapping("/saml2/authenticate/eauth")
    ResponseEntity<Void> unavailable() {
        String message = URLEncoder.encode("еАвтентикация не е достъпна в момента — опитайте отново след няколко минути.",
                StandardCharsets.UTF_8);
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, eauthProperties.frontendCallbackUrl() + "?error=" + message).build();
    }
}
