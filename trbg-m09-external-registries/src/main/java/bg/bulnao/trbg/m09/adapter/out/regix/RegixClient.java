package bg.bulnao.trbg.m09.adapter.out.regix;

import bg.bulnao.trbg.kernel.BoundedHttp;
import bg.bulnao.trbg.m09.domain.RegixCallLogEntry;
import bg.bulnao.trbg.m09.domain.RegixUnavailableException;
import bg.bulnao.trbg.m09.port.out.RegixCallLogPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Изпраща една SOAP заявка към {@code RegiXEntryPointV2.svc/basic} с клиентски
 * сертификат (mTLS от PKCS12) и връща полезния {@code Response} елемент.
 *
 * <p><b>Хвърля {@link RegixUnavailableException}</b> при мрежова грешка, timeout,
 * HTTP != 200, неразбираем XML, или {@code HasError=true} — за разлика от
 * по-старата версия, която ги поглъщаше тихо. Съществуващите потребители на
 * М09 портовете (М01 autofill, М03 равнение) минават през
 * {@code ExternalRegistryService#safe(...)}, който я хваща и възпроизвежда
 * стария деградиран режим (без промяна в поведението им). Новите
 * {@code checkPersonAlive}/{@code checkEntityAlive} я хващат изрично, за да
 * различат „недостъпен" от „намерен, но не терминален" (виж
 * docs/regix-integration.md). „Access denied" се логва като {@code ERROR}
 * (конфигурационен проблем), останалото като {@code WARN}.
 *
 * <p>Всяко извикване (успех или грешка) се записва в {@code regix_call_log}
 * през {@link RegixCallLogPort} — грешка в логването никога не бива да
 * съборя реалната справка (виж {@link #logCall}).
 */
final class RegixClient {

    private static final Logger log = LoggerFactory.getLogger(RegixClient.class);

    private final HttpClient http;
    private final URI endpoint;
    private final RegixProperties props;
    private final RegixCallLogPort callLog;

    private RegixClient(HttpClient http, URI endpoint, RegixProperties props, RegixCallLogPort callLog) {
        this.http = http;
        this.endpoint = endpoint;
        this.props = props;
        this.callLog = callLog;
    }

    static RegixClient create(RegixProperties props, RegixCallLogPort callLog) {
        if (props.endpoint() == null || props.endpoint().isBlank()) {
            throw new IllegalStateException("trbg.regix.endpoint е задължителен при mode=" + props.mode());
        }
        if (props.keystorePath() == null || props.keystorePath().isBlank()) {
            throw new IllegalStateException("trbg.regix.keystore-path е задължителен при mode=" + props.mode());
        }
        try {
            char[] pass = props.keystorePassword() == null ? new char[0] : props.keystorePassword().toCharArray();
            KeyStore ks = KeyStore.getInstance("PKCS12");
            try (InputStream in = Files.newInputStream(Path.of(props.keystorePath()))) {
                ks.load(in, pass);
            }
            KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            kmf.init(ks, pass);
            SSLContext ssl = SSLContext.getInstance("TLS");
            // truststore = null → системният на JVM; RegiX сървърът е публичен (Let's Encrypt/*.egov.bg)
            ssl.init(kmf.getKeyManagers(), null, null);
            HttpClient client = HttpClient.newBuilder()
                    .sslContext(ssl)
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
            return new RegixClient(client, URI.create(props.endpoint()), props, callLog);
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Неуспешно инициализиране на RegiX клиента (keystore: " + props.keystorePath() + ")", e);
        }
    }

    /**
     * @param maskedSubject последните 4 символа на заявявания идентификатор (за лога) — {@code null} допустимо
     * @throws RegixUnavailableException при всякакъв проблем (мрежа/HTTP/парсинг/{@code HasError})
     */
    Optional<Element> execute(String operation, String argumentXml, RegixCallContext ctx, String maskedSubject) {
        Instant start = Instant.now();
        String body = RegixSoap.envelope(operation, argumentXml, ctx, props);
        HttpResponse<byte[]> resp;
        try {
            HttpRequest req = HttpRequest.newBuilder(endpoint)
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "text/xml;charset=UTF-8")
                    .header("SOAPAction", RegixSoap.SOAP_ACTION)
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            resp = BoundedHttp.send(http, req, HttpResponse.BodyHandlers.ofByteArray(), Duration.ofSeconds(20));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("RegiX {} — прекъснато", operation);
            logCall(operation, ctx, maskedSubject, start, null, "UNAVAILABLE", "прекъснато", body, null);
            throw new RegixUnavailableException("RegiX " + operation + " — прекъснато");
        } catch (Exception e) {
            log.warn("RegiX {} — мрежова грешка: {}", operation, e.toString());
            logCall(operation, ctx, maskedSubject, start, null, "UNAVAILABLE", e.toString(), body, null);
            throw new RegixUnavailableException("RegiX " + operation + " — мрежова грешка: " + e);
        }
        if (resp.statusCode() != 200) {
            log.warn("RegiX {} — HTTP {}", operation, resp.statusCode());
            logCall(operation, ctx, maskedSubject, start, resp.statusCode(), "UNAVAILABLE",
                    "HTTP " + resp.statusCode(), body, new String(resp.body(), StandardCharsets.UTF_8));
            throw new RegixUnavailableException("RegiX " + operation + " — HTTP " + resp.statusCode());
        }
        RegixSoap.Result result;
        String responseText = new String(resp.body(), StandardCharsets.UTF_8);
        try {
            result = RegixSoap.parse(resp.body());
        } catch (RuntimeException e) {
            log.warn("RegiX {} — неразбираем отговор: {}", operation, e.toString());
            logCall(operation, ctx, maskedSubject, start, resp.statusCode(), "UNAVAILABLE",
                    "неразбираем отговор: " + e, body, responseText);
            throw new RegixUnavailableException("RegiX " + operation + " — неразбираем отговор");
        }
        if (result.hasError()) {
            String outcome = result.accessDenied() ? "ACCESS_DENIED" : "HAS_ERROR";
            if (result.accessDenied()) {
                log.error("RegiX {} — отказан достъп: {} — проверете сертификата/OID (docs/regix-setup.md)",
                        operation, result.error());
            } else {
                log.warn("RegiX {} — грешка: {}", operation, result.error());
            }
            logCall(operation, ctx, maskedSubject, start, resp.statusCode(), outcome, result.error(), body, responseText);
            throw new RegixUnavailableException("RegiX " + operation + " — " + result.error());
        }
        String outcome = result.payload().isPresent() ? "SUCCESS" : "NOT_FOUND";
        logCall(operation, ctx, maskedSubject, start, resp.statusCode(), outcome, null, body, responseText);
        return result.payload();
    }

    private void logCall(String operation, RegixCallContext ctx, String maskedSubject, Instant start,
                          Integer httpStatus, String outcome, String errorMessage, String requestXml, String responseXml) {
        try {
            long durationMs = Duration.between(start, Instant.now()).toMillis();
            boolean raw = props.logRawXml();
            callLog.record(new RegixCallLogEntry(operation, start, durationMs, httpStatus, outcome, errorMessage,
                    ctx.serviceUri(), maskedSubject, raw ? requestXml : null, raw ? responseXml : null));
        } catch (RuntimeException e) {
            log.warn("Неуспешно логване на RegiX извикване: {}", e.toString());
        }
    }
}
