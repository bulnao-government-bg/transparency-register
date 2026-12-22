package bg.bulnao.trbg.m09.adapter.out.regix;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.util.Optional;

import static bg.bulnao.trbg.m09.adapter.out.regix.RegixXml.escape;

/**
 * Изграждане на SOAP плика за {@code RegiXEntryPointV2.svc/basic} и
 * разопаковане на {@code ServiceResultData}. Отделено от {@link RegixClient}
 * (който прави само HTTP+mTLS), за да е тестваемо без мрежа.
 */
final class RegixSoap {

    static final String NS_REG = "http://egov.bg/RegiX";
    static final String NS_SIG = "http://egov.bg/RegiX/SignedData";
    static final String SOAP_ACTION = "http://egov.bg/RegiX/IRegiXEntryPointV2/Execute";

    private RegixSoap() {
    }

    /** Резултат от разопаковане: {@code accessDenied} и {@code error} са налични само при HasError. */
    record Result(boolean hasError, boolean accessDenied, String error, Element responsePayload) {

        static Result error(boolean accessDenied, String message) {
            return new Result(true, accessDenied, message, null);
        }

        static Result ok(Element payload) {
            return new Result(false, false, null, payload);
        }

        Optional<Element> payload() {
            return Optional.ofNullable(responsePayload);
        }
    }

    static String envelope(String operation, String argumentXml, RegixCallContext ctx, RegixProperties props) {
        StringBuilder cc = new StringBuilder();
        cc.append("<sig:ServiceURI>").append(escape(ctx.serviceUri())).append("</sig:ServiceURI>");
        cc.append("<sig:ServiceType>").append(escape(ctx.serviceType())).append("</sig:ServiceType>");
        opt(cc, "EmployeeIdentifier", props.employeeIdentifier());
        opt(cc, "EmployeeNames", props.employeeNames());
        opt(cc, "EmployeeAditionalIdentifier", ctx.employeeAdditionalIdentifier());
        opt(cc, "EmployeePosition", props.employeePosition());
        opt(cc, "AdministrationOId", props.administrationOid());
        opt(cc, "AdministrationName", props.administrationName());
        opt(cc, "ResponsiblePersonIdentifier", props.responsiblePerson());
        cc.append("<sig:LawReason>").append(escape(ctx.lawReason())).append("</sig:LawReason>");

        return "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\""
                + " xmlns:reg=\"" + NS_REG + "\" xmlns:sig=\"" + NS_SIG + "\">"
                + "<soapenv:Header/><soapenv:Body><reg:Execute><reg:request><sig:ServiceRequestData>"
                + "<sig:RequestProcessing/><sig:ResponseProcessing/>"
                + "<sig:Operation>" + escape(operation) + "</sig:Operation>"
                + "<sig:Argument>" + argumentXml + "</sig:Argument>"
                + "<sig:CallContext>" + cc + "</sig:CallContext>"
                + "<sig:SignResult>false</sig:SignResult>"
                + "<sig:ReturnAccessMatrix>false</sig:ReturnAccessMatrix>"
                + "</sig:ServiceRequestData></reg:request></reg:Execute></soapenv:Body></soapenv:Envelope>";
    }

    private static void opt(StringBuilder sb, String name, String value) {
        if (value != null && !value.isBlank()) {
            sb.append("<sig:").append(name).append('>').append(escape(value)).append("</sig:").append(name).append('>');
        }
    }

    static Result parse(byte[] soapResponse) {
        Document doc = RegixXml.parse(soapResponse);
        Element srd = RegixXml.descendant(doc, "ServiceResultData").orElse(null);
        if (srd == null) {
            return Result.error(false, "липсва ServiceResultData");
        }
        if ("true".equalsIgnoreCase(RegixXml.text(srd, "HasError"))) {
            String err = RegixXml.text(srd, "Error");
            return Result.error(err != null && err.contains("Access denied"), err);
        }
        Element payload = RegixXml.child(srd, "Data")
                .flatMap(d -> RegixXml.child(d, "Response"))
                .flatMap(RegixXml::firstChildElement)
                .orElse(null);
        return Result.ok(payload);
    }
}
