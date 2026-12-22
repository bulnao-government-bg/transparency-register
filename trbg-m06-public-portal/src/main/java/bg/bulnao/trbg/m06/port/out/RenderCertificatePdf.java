package bg.bulnao.trbg.m06.port.out;

import bg.bulnao.trbg.m06.domain.CertificateContent;

/** Рендира удостоверението (Приложение А дизайн, landscape A4) до PDF байтове. */
public interface RenderCertificatePdf {

    byte[] render(CertificateContent content);

    /** Растеризирано PNG изображение на визията на институционалния печат — за appearance-а на
     * истинския PDF signature widget (виж CertificatePdfSigner), не за вграждане като decorative
     * &lt;img&gt; в основния сертификат. */
    byte[] renderSealWidgetImage(CertificateContent content);
}
