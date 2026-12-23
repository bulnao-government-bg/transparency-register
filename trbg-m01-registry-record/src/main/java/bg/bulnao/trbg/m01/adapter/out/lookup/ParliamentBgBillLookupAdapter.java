package bg.bulnao.trbg.m01.adapter.out.lookup;

import bg.bulnao.trbg.kernel.BoundedHttp;
import bg.bulnao.trbg.m01.port.out.ParliamentBillLookupPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Реален (не mock) lookup на законопроект в Народното събрание по сигнатура — през
 * официалното JSON API на parliament.bg ({@code POST /api/v1/fn-bills}, документирано на
 * parliament.bg/pub/api.html → "Законодателство" → "Законопроекти търсене"), намерено след
 * по-ранен неуспешен опит директно да се чете {@code parliament.bg/bg/bills} (SPA, връща
 * само празна обвивка на HTTP GET). Профилната страница на конкретен законопроект е на
 * {@code https://www.parliament.bg/bg/bills/ID/{id}} — забележете сегмента {@code /ID/}:
 * без него (напр. {@code /bg/bills/{id}}) HTTP-то си връща 200 (SPA fallback), но
 * client-side router-ът на сайта НЕ разпознава пътя и не показва профила на законопроекта —
 * потвърдено от потребителя с реален линк от живия сайт.
 *
 * <p>Деградиран режим (М09 конвенция): мрежова грешка, timeout или неочакван отговор връщат
 * {@link Optional#empty()} — НИКОГА изключение — потребителят просто попълва полетата ръчно.
 * Не е верифицирано дали production хостът (виж docs/PROJECT_STATUS.md) има изходящ HTTPS
 * достъп до {@code www.parliament.bg}.
 */
@Component
public class ParliamentBgBillLookupAdapter implements ParliamentBillLookupPort {

    private static final Logger log = LoggerFactory.getLogger(ParliamentBgBillLookupAdapter.class);

    private static final String SEARCH_URL = "https://www.parliament.bg/api/v1/fn-bills";
    private static final String BILL_PAGE_URL = "https://www.parliament.bg/bg/bills/ID/";
    private static final Pattern SIGNATURE_FORMAT = Pattern.compile("^\\d{2}-\\d{3}-\\d{2}-\\d{1,5}$");

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public Optional<ParliamentBillInfo> lookup(String signature) {
        if (signature == null || !SIGNATURE_FORMAT.matcher(signature.trim()).matches()) {
            return Optional.empty();
        }
        String sign = signature.trim();
        try {
            String body = "L_Act_sign=" + urlEncode(sign) + "&search=1";
            HttpRequest request = HttpRequest.newBuilder(URI.create(SEARCH_URL))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = BoundedHttp.send(httpClient, request,
                    HttpResponse.BodyHandlers.ofString(), Duration.ofSeconds(8));
            if (response.statusCode() != 200) {
                return Optional.empty();
            }
            return extractMatch(response.body(), sign);
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("Неуспешна справка в parliament.bg за сигнатура {}: {}", sign, e.toString());
            return Optional.empty();
        } catch (RuntimeException e) {
            log.warn("Неочаквана грешка при справка в parliament.bg за сигнатура {}: {}", sign, e.toString());
            return Optional.empty();
        }
    }

    private Optional<ParliamentBillInfo> extractMatch(String json, String signature) {
        try {
            JsonNode root = objectMapper.readTree(json);
            if (!root.isArray()) {
                return Optional.empty();
            }
            for (JsonNode bill : root) {
                if (signature.equals(bill.path("L_Act_sign").asText(null))) {
                    String title = bill.path("L_ActL_title").asText(null);
                    long id = bill.path("L_Act_id").asLong(-1);
                    if (title == null || title.isBlank() || id < 0) {
                        return Optional.empty();
                    }
                    return Optional.of(new ParliamentBillInfo(title.trim(), BILL_PAGE_URL + id));
                }
            }
            return Optional.empty();
        } catch (RuntimeException e) {
            log.warn("Неразпознат отговор от parliament.bg за сигнатура {}: {}", signature, e.toString());
            return Optional.empty();
        }
    }

    private static String urlEncode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
