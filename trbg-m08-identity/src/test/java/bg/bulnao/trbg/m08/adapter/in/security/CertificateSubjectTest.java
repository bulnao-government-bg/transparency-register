package bg.bulnao.trbg.m08.adapter.in.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CertificateSubjectTest {

    @Test
    void extracts_egn_from_the_eidas_pnobg_form() {
        assertThat(CertificateSubject.extractNationalId(
                "CN=ИВАН ТЕСТОВ ДРАГАНОВ,serialNumber=PNOBG-9005171234,O=Борика,C=BG"))
                .contains("9005171234");
    }

    @Test
    void extracts_egn_from_the_bare_and_prefixed_forms() {
        assertThat(CertificateSubject.extractNationalId("serialNumber=EGN8503229879,C=BG")).contains("8503229879");
        assertThat(CertificateSubject.extractNationalId("2.5.4.5=8503229879, C=BG")).contains("8503229879");
        assertThat(CertificateSubject.extractNationalId("CN=X, OID.2.5.4.5=EGN:8503229879")).contains("8503229879");
    }

    @Test
    void returns_empty_when_no_ten_digit_identifier_present() {
        assertThat(CertificateSubject.extractNationalId("CN=Служебен сертификат,O=Сметна палата,C=BG")).isEmpty();
        assertThat(CertificateSubject.extractNationalId(null)).isEmpty();
        assertThat(CertificateSubject.extractNationalId("")).isEmpty();
    }

    @Test
    void does_not_grab_a_longer_number_as_a_ten_digit_id() {
        // 13-цифрен ЕИК в друг атрибут не бива да мине за ЕГН, ако serialNumber липсва
        assertThat(CertificateSubject.extractNationalId("CN=X, OU=123456789012345, C=BG")).isEmpty();
    }
}
