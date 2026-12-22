package bg.bulnao.trbg.partner;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.List;

/**
 * Доверие между обратния прокси (nginx) и {@code trbg-app} — виж
 * {@code docs/adr/ADR-0003-auth-planes.md} § „Доверие nginx↔app" (Q15).
 *
 * <p>Когато {@code trbg.internal.gateway-secret} е зададен:
 * <ul>
 *   <li>заявките към {@code /api/v1/partner/**} трябва да носят
 *       {@code X-Internal-Gateway} с точната стойност — иначе 403 (директен достъп
 *       към приложението, заобикаляйки прокси-то);</li>
 *   <li>всяка заявка, носеща {@code X-Client-*} / {@code X-Internal-*} хедър БЕЗ
 *       валидната тайна, се отхвърля с 403 (опит за спуфинг на самоличност —
 *       напр. {@code X-Client-EGN}, който nginx поставя за служебния вход).</li>
 * </ul>
 *
 * <p>Когато тайната НЕ е зададена (разработка / текущ деплой без прокси) — филтърът
 * е no-op и логва предупреждение при старт.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class InternalGatewayFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(InternalGatewayFilter.class);
    private static final String GATEWAY_HEADER = "X-Internal-Gateway";
    private static final List<String> SPOOFABLE_PREFIXES = List.of("x-client-", "x-internal-");

    private final String gatewaySecret;

    public InternalGatewayFilter(@Value("${trbg.internal.gateway-secret:}") String gatewaySecret) {
        this.gatewaySecret = gatewaySecret == null ? "" : gatewaySecret.trim();
        if (this.gatewaySecret.isEmpty()) {
            log.warn("trbg.internal.gateway-secret не е зададен — партньорската равнина не е защитена "
                    + "от директен достъп, а X-Client-* хедъри не се филтрират. ОК само за разработка "
                    + "без обратен прокси (виж ADR-0003).");
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (gatewaySecret.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }

        boolean trusted = constantTimeEquals(gatewaySecret, request.getHeader(GATEWAY_HEADER));

        if (!trusted && carriesSpoofableHeader(request)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Недопустим хедър без валиден шлюз.");
            return;
        }
        if (!trusted && request.getRequestURI().startsWith("/api/v1/partner/")) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Партньорският API е достъпен само през шлюза.");
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean constantTimeEquals(String expected, String actual) {
        if (actual == null) {
            return false;
        }
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }

    private static boolean carriesSpoofableHeader(HttpServletRequest request) {
        for (String name : Collections.list(request.getHeaderNames())) {
            String lower = name.toLowerCase();
            if (lower.equals(GATEWAY_HEADER.toLowerCase())) {
                continue; // самата (грешна) тайна — обработва се от проверката за партньорски път
            }
            for (String prefix : SPOOFABLE_PREFIXES) {
                if (lower.startsWith(prefix)) {
                    return true;
                }
            }
        }
        return false;
    }
}
