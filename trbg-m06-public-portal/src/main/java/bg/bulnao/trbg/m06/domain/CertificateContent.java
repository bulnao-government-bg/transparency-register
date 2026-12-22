package bg.bulnao.trbg.m06.domain;

/**
 * Данни за попълване на удостоверението (Приложение А дизайн) — вече резолвирани до
 * показваем текст (номенклатурни кодове → описания, дати → форматиран текст), за да остане
 * {@code RenderCertificatePdf} чист "данни → PDF байтове" рендер, без да пипа М11/URL логика.
 */
public record CertificateContent(String fullNameOrEntityName, String registrationNumber,
                                  String registrationDate, String issueDate, String spheresOfActivityJoined,
                                  String interestAreasJoined, String verifyUrl) {
}
