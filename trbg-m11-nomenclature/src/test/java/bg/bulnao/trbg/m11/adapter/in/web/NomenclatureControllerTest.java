package bg.bulnao.trbg.m11.adapter.in.web;

import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.port.in.ReadNomenclature;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class NomenclatureControllerTest {

    /** Каквато и да е зоната на сървъра, „днес“ е по София (по всяко време поне едната зона е на друга дата). */
    @ParameterizedTest
    @ValueSource(strings = {"Etc/GMT+12", "Etc/GMT-14"})
    void today_is_the_date_in_sofia(String serverZone) {
        TimeZone original = TimeZone.getDefault();
        ReadNomenclature read = mock(ReadNomenclature.class);
        try {
            TimeZone.setDefault(TimeZone.getTimeZone(serverZone));
            new NomenclatureController(read).byType(NomenclatureType.values()[0].name(), null);
        } finally {
            TimeZone.setDefault(original);
        }
        ArgumentCaptor<LocalDate> date = ArgumentCaptor.forClass(LocalDate.class);
        verify(read).activeOn(any(), date.capture());
        assertThat(date.getValue()).isEqualTo(LocalDate.now(ZoneId.of("Europe/Sofia")));
    }
}
