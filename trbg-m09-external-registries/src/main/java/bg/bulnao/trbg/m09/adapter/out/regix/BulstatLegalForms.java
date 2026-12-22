package bg.bulnao.trbg.m09.adapter.out.regix;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Properties;

/**
 * Номенклатура "Правна форма" на БУЛСТАТ: код → описание ({@code bulstat-legal-forms.properties}) и
 * съкращение само за формите със стандартно такова. Непознат код → {@code null}.
 */
final class BulstatLegalForms {

    private static final Map<String, String> ABBR = Map.of(
            "455", "СД", "456", "ООД", "457", "ЕООД", "458", "АД", "459", "ЕАД",
            "460", "КД", "461", "КДА", "462", "ЕТ", "472", "ДЗЗД");

    private static final Properties NAMES = load();

    private BulstatLegalForms() {
    }

    static String name(String code) {
        return code == null ? null : NAMES.getProperty(code.trim());
    }

    static String abbr(String code) {
        return code == null ? null : ABBR.get(code.trim());
    }

    private static Properties load() {
        Properties p = new Properties();
        try (InputStream in = BulstatLegalForms.class.getResourceAsStream("/bulstat-legal-forms.properties")) {
            if (in == null) {
                throw new IllegalStateException("Липсва bulstat-legal-forms.properties");
            }
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return p;
    }
}
