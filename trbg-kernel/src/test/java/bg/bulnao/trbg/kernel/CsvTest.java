package bg.bulnao.trbg.kernel;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CsvTest {

    @Test
    void quotes_by_separator_and_neutralises_formulas() {
        assertThat(Csv.row(',', "a,b", "x;y", null, "=1+1", "Иван \"Ванко\""))
                .isEqualTo("\"a,b\",x;y,,'=1+1,\"Иван \"\"Ванко\"\"\"");
        assertThat(Csv.row(';', "a,b", "x;y", "-5")).isEqualTo("a,b;\"x;y\";'-5");
    }
}
