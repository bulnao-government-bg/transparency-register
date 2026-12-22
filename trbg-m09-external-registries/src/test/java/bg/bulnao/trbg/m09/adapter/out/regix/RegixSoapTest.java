package bg.bulnao.trbg.m09.adapter.out.regix;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class RegixSoapTest {

    private static final RegixProperties PROPS = new RegixProperties(
            RegixProperties.Mode.TEST, "https://x/basic", "/x.p12", "pw",
            "2.16.100.1.1.208024.1.1", "Сметна палата на Република България",
            "emp@bulnao.bg", "Иван Иванов", "Инспектор", "resp@bulnao.bg",
            "чл. 12, ал. 2 ЗППИ", "чл. 8, ал. 2", 100, false);

    @Test
    void envelope_carries_operation_argument_and_ordered_call_context() {
        String env = RegixSoap.envelope("Some.Operation",
                "<ValidPersonRequest xmlns=\"ns\"><EGN>8506258485</EGN></ValidPersonRequest>",
                RegixCallContext.registration("draft-42", "чл. 12, ал. 2 ЗППИ", "user-7"), PROPS);

        assertThat(env).contains("<sig:Operation>Some.Operation</sig:Operation>");
        assertThat(env).contains("<EGN>8506258485</EGN>");
        assertThat(env).contains("<sig:AdministrationOId>2.16.100.1.1.208024.1.1</sig:AdministrationOId>");
        assertThat(env).contains("<sig:EmployeeAditionalIdentifier>user-7</sig:EmployeeAditionalIdentifier>");
        assertThat(env).contains("<sig:SignResult>false</sig:SignResult>");
        // ServiceURI трябва да е преди ServiceType, LawReason — след Administration полетата (xs:sequence)
        assertThat(env.indexOf("ServiceURI")).isLessThan(env.indexOf("ServiceType"));
        assertThat(env.indexOf("AdministrationName")).isLessThan(env.indexOf("<sig:LawReason>"));
    }

    @Test
    void parse_extracts_response_payload_on_success() {
        String soap = """
                <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body>
                <ExecuteResponse xmlns="http://egov.bg/RegiX"><ExecuteResult>
                <ServiceResultData xmlns="http://egov.bg/RegiX/SignedData">
                <IsReady>true</IsReady>
                <Data id="d"><Request id="q"/><Response id="r">
                <ValidPersonResponse xmlns="http://egov.bg/RegiX/GRAO/NBD/ValidPersonResponse">
                <FirstName>Живко</FirstName><FamilyName>Христов</FamilyName><DeathDate>1972-01-05</DeathDate>
                </ValidPersonResponse></Response></Data>
                <HasError>false</HasError><Error xsi:nil="true" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"/>
                <ServiceCallID>1</ServiceCallID></ServiceResultData></ExecuteResult></ExecuteResponse>
                </s:Body></s:Envelope>""";

        RegixSoap.Result r = RegixSoap.parse(soap.getBytes(StandardCharsets.UTF_8));

        assertThat(r.hasError()).isFalse();
        assertThat(r.payload()).isPresent();
        assertThat(RegixXml.text(r.payload().orElseThrow(), "FirstName")).isEqualTo("Живко");
        assertThat(RegixXml.text(r.payload().orElseThrow(), "DeathDate")).isEqualTo("1972-01-05");
    }

    @Test
    void parse_flags_access_denied() {
        String soap = """
                <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body>
                <ExecuteResponse xmlns="http://egov.bg/RegiX"><ExecuteResult>
                <ServiceResultData xmlns="http://egov.bg/RegiX/SignedData">
                <IsReady>false</IsReady><Data xsi:nil="true" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"/>
                <HasError>true</HasError><Error>Access denied! ConsumerCertificate is not found.</Error>
                </ServiceResultData></ExecuteResult></ExecuteResponse></s:Body></s:Envelope>""";

        RegixSoap.Result r = RegixSoap.parse(soap.getBytes(StandardCharsets.UTF_8));

        assertThat(r.hasError()).isTrue();
        assertThat(r.accessDenied()).isTrue();
        assertThat(r.payload()).isEmpty();
    }
}
