package bg.bulnao.trbg.m01.adapter.out.lookup;

import bg.bulnao.trbg.kernel.BoundedHttp;
import bg.bulnao.trbg.m01.port.out.PublicConsultationLookupPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Реален (не mock) lookup към Портала за обществени консултации (strategy.bg) — сайтът е
 * сървърно рендиран (за разлика от parliament.bg/bg/bills, който е SPA и не може да се чете
 * директно от бекенда, виж бележката в {@code RegistryLookupsController}), така че директен
 * HTTP GET + извличане на {@code <h1>} заглавието работи.
 *
 * <p>Деградиран режим (М09 конвенция): мрежова грешка, timeout или неочакван HTML връщат
 * {@link Optional#empty()} — НИКОГА изключение — така потребителят просто попълва полетата
 * ръчно вместо формата да гръмне. Тази среда/сървърът, на който тече {@code trbg-app}, трябва
 * да има изходящ HTTPS достъп до {@code www.strategy.bg}; не е верифицирано дали текущият
 * production хост (виж docs/PROJECT_STATUS.md) има такъв достъп.
 */
@Component
public class StrategyBgPublicConsultationAdapter implements PublicConsultationLookupPort {

    private static final Logger log = LoggerFactory.getLogger(StrategyBgPublicConsultationAdapter.class);

    private static final String BASE_URL = "https://www.strategy.bg/bg/public-consultations/";
    private static final Pattern H1 = Pattern.compile("<h1[^>]*>(.*?)</h1>", Pattern.DOTALL);
    private static final Pattern TITLE_TAG = Pattern.compile("<title>(.*?)</title>", Pattern.DOTALL);
    private static final Pattern TAG = Pattern.compile("<[^>]+>");
    private static final Pattern LEADING_BRACKET = Pattern.compile("^\\s*\\[[^\\]]*\\]\\s*");

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Override
    public Optional<PublicConsultationInfo> lookup(String consultationNumber) {
        String number = normalize(consultationNumber);
        if (number.isEmpty()) {
            return Optional.empty();
        }
        String link = BASE_URL + number;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(link))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
            HttpResponse<String> response = BoundedHttp.send(httpClient, request,
                    HttpResponse.BodyHandlers.ofString(), Duration.ofSeconds(8));
            if (response.statusCode() != 200) {
                return Optional.empty();
            }
            return extractTitle(response.body()).map(title -> new PublicConsultationInfo(title, link));
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("Неуспешна справка в strategy.bg за консултация {}: {}", number, e.toString());
            return Optional.empty();
        } catch (RuntimeException e) {
            log.warn("Неочаквана грешка при справка в strategy.bg за консултация {}: {}", number, e.toString());
            return Optional.empty();
        }
    }

    private static String normalize(String consultationNumber) {
        if (consultationNumber == null) {
            return "";
        }
        String digitsOnly = consultationNumber.replaceAll("(?i)-K$", "").trim();
        return digitsOnly.matches("\\d{1,6}") ? digitsOnly : "";
    }

    private static Optional<String> extractTitle(String html) {
        String raw = firstGroup(H1, html).or(() -> firstGroup(TITLE_TAG, html)).orElse(null);
        if (raw == null) {
            return Optional.empty();
        }
        String cleaned = TAG.matcher(raw).replaceAll("");
        cleaned = LEADING_BRACKET.matcher(cleaned).replaceFirst("");
        cleaned = cleaned.replace("&amp;", "&").replace("&quot;", "\"")
                .replace("&#039;", "'").replace("&nbsp;", " ").trim();
        return cleaned.isEmpty() ? Optional.empty() : Optional.of(cleaned);
    }

    private static Optional<String> firstGroup(Pattern pattern, String input) {
        Matcher m = pattern.matcher(input);
        return m.find() ? Optional.of(m.group(1)) : Optional.empty();
    }
}
