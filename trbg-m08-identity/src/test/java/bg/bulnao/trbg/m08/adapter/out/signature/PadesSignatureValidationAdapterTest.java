package bg.bulnao.trbg.m08.adapter.out.signature;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.domain.SignatureFormat;
import bg.bulnao.trbg.m08.domain.SignatureValidationResult;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureInterface;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.CRLDistPoint;
import org.bouncycastle.asn1.x509.CRLReason;
import org.bouncycastle.asn1.x509.DistributionPoint;
import org.bouncycastle.asn1.x509.DistributionPointName;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.cert.X509v2CRLBuilder;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.CMSTypedData;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Security;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Calendar;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PadesSignatureValidationAdapterTest {

    static {
        Security.addProvider(new BouncyCastleProvider());
    }

    /** Тестов доставчик на КЕП — единственият доверен root за адаптера в тези тестове. */
    private static final KeyPair CA_KEYS = generateKeyPair();
    private static final X509Certificate CA_CERT = issue("CN=Test QTSP Root", CA_KEYS, "CN=Test QTSP Root", CA_KEYS, true, 3650);

    private final PadesSignatureValidationAdapter adapter = new PadesSignatureValidationAdapter(false, new QtspCertificates(false, pem(CA_CERT)));

    @Test
    void accepts_a_correctly_signed_document_with_matching_hash_and_identity() throws Exception {
        KeyPair keyPair = generateKeyPair();
        // PNOBG + 10-цифрено ЕГН в subject serialNumber — ETSI формат за български КЕП
        X509Certificate cert = generateCertificate(keyPair, "PNOBG-9005171234");
        byte[] unsignedPdf = samplePdf();
        byte[] signedPdf = sign(unsignedPdf, keyPair.getPrivate(), cert);
        // С един-единствен подпис, /ByteRange-ът на този подпис (и първи, и последен) покрива
        // целия документ, така че префиксът, който adapter-ът хешира, е signedPdf изцяло.
        String expectedHash = sha256Hex(signedPdf);

        SignatureValidationResult result = adapter.validate(signedPdf, SignatureFormat.PADES,
                expectedHash, "9005171234");

        assertThat(result.valid()).isTrue();
        assertThat(result.signerIdentity()).isEqualTo("9005171234");
    }

    /** 60 MB нули в служебен поток: без проверката PDFBox ги разгъва в паметта още при отварянето. */
    @Test
    void refuses_a_small_file_that_inflates_to_an_unreasonable_size() throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        out.write("%PDF-1.5\n1 0 obj\n<</Type/ObjStm/N 1/First 4/Filter/FlateDecode>>stream\r\n".getBytes());
        java.util.zip.DeflaterOutputStream deflated = new java.util.zip.DeflaterOutputStream(out);
        for (int i = 0; i < 60; i++) {
            deflated.write(new byte[1024 * 1024]);
        }
        deflated.finish();
        out.write("\nendstream\nendobj\n%%EOF".getBytes());

        assertRefusedBeforeParsing(out.toByteArray(), "Разгънатият PDF надвишава допустимия размер.");
        assertRefusedBeforeParsing("%PDF-1.5 <</Filter/#4cZWDecode>>".getBytes(),
                "PDF с шифроване или необичайно кодиране не се приема.");
    }

    private void assertRefusedBeforeParsing(byte[] pdf, String reason) throws Exception {
        var check = PadesSignatureValidationAdapter.class.getDeclaredMethod("requireReasonableSize", byte[].class);
        check.setAccessible(true);
        assertThatThrownBy(() -> check.invoke(null, (Object) pdf)).hasRootCauseMessage(reason);
        assertThat(adapter.signedRevision(pdf)).isSameAs(pdf);
        assertThat(adapter.validate(pdf, SignatureFormat.PADES, "h", "9005171234").valid()).isFalse();
    }

    @Test
    void rejects_when_declarant_identity_does_not_match_certificate() throws Exception {
        KeyPair keyPair = generateKeyPair();
        X509Certificate cert = generateCertificate(keyPair, "PNOBG-9005171234");
        byte[] unsignedPdf = samplePdf();
        byte[] signedPdf = sign(unsignedPdf, keyPair.getPrivate(), cert);
        String expectedHash = sha256Hex(signedPdf);

        SignatureValidationResult result = adapter.validate(signedPdf, SignatureFormat.PADES,
                expectedHash, "0000000000"); // различно ЕГН от сертификата

        assertThat(result.valid()).isFalse();
    }

    @Test
    void skip_egn_check_accepts_a_mismatched_identity_but_still_enforces_crypto_and_content_checks() throws Exception {
        PadesSignatureValidationAdapter skippingAdapter = new PadesSignatureValidationAdapter(true, new QtspCertificates(false, pem(CA_CERT)));
        KeyPair keyPair = generateKeyPair();
        X509Certificate cert = generateCertificate(keyPair, "PNOBG-9005171234");
        byte[] signedPdf = sign(samplePdf(), keyPair.getPrivate(), cert);
        String expectedHash = sha256Hex(signedPdf);

        SignatureValidationResult mismatched = skippingAdapter.validate(signedPdf, SignatureFormat.PADES,
                expectedHash, "0000000000"); // различно ЕГН — приема се, защото проверката е изключена
        assertThat(mismatched.valid()).isTrue();

        SignatureValidationResult badHash = skippingAdapter.validate(signedPdf, SignatureFormat.PADES,
                "0000000000000000000000000000000000000000000000000000000000000000", "9005171234");
        assertThat(badHash.valid()).isFalse(); // останалите проверки си остават задължителни
    }

    @Test
    void accepts_a_two_signature_document_matching_institutional_seal_and_declarant_identity() throws Exception {
        // Стъпка 1: институционален печат (Task 7) върху необработена декларация — сертификатът
        // не носи PNOBG, институцията не се идентифицира с ЕГН/ЛНЧ.
        KeyPair institutionalKeyPair = generateKeyPair();
        X509Certificate institutionalCert = generateCertificate(institutionalKeyPair, "INSTITUTIONAL-SEAL-001");
        byte[] unsignedPdf = samplePdf();
        byte[] sealedPdf = sign(unsignedPdf, institutionalKeyPair.getPrivate(), institutionalCert);
        // Точно това щеше да съхрани Task 7 като sealed_declaration_hash — хеш на целия,
        // еднократно подписан файл, както е свален от декларатора.
        String expectedHash = sha256Hex(sealedPdf);

        // Стъпка 2: декларантът подписва свалената (вече запечатана) декларация — втори,
        // инкрементален подпис върху sealedPdf, не върху unsignedPdf.
        KeyPair declarantKeyPair = generateKeyPair();
        X509Certificate declarantCert = generateCertificate(declarantKeyPair, "PNOBG-9005171234");
        byte[] doublySignedPdf = sign(sealedPdf, declarantKeyPair.getPrivate(), declarantCert);

        SignatureValidationResult result = adapter.validate(doublySignedPdf, SignatureFormat.PADES,
                expectedHash, "9005171234");

        assertThat(result.valid()).isTrue();
        // Идентичността трябва да идва от ПОСЛЕДНИЯ (декларантски) подпис, не от първия.
        assertThat(result.signerIdentity()).isEqualTo("9005171234");
    }

    @Test
    void rejects_when_content_hash_does_not_match() throws Exception {
        KeyPair keyPair = generateKeyPair();
        X509Certificate cert = generateCertificate(keyPair, "PNOBG-9005171234");
        byte[] unsignedPdf = samplePdf();
        byte[] signedPdf = sign(unsignedPdf, keyPair.getPrivate(), cert);

        SignatureValidationResult result = adapter.validate(signedPdf, SignatureFormat.PADES,
                "0000000000000000000000000000000000000000000000000000000000000000", "9005171234");

        assertThat(result.valid()).isFalse();
    }

    @Test
    void accepts_a_signature_whose_cms_embeds_the_whole_chain_before_the_signer_certificate() throws Exception {
        // Реалните български КЕП (B-Trust, StampIT, Infonotary) вграждат цялата верига;
        // редът в ASN.1 SET-а не е гарантиран, така че "първият" сертификат в CMS-а спокойно
        // може да е междинен CA. Тук нарочно е точно така.
        KeyPair caKeyPair = generateKeyPair();
        X509Certificate caCert = generateCertificate(caKeyPair, "PNOBG-0000000001");
        KeyPair declarantKeyPair = generateKeyPair();
        X509Certificate declarantCert = generateCertificate(declarantKeyPair, "PNOBG-9005171234");

        byte[] signedPdf = sign(samplePdf(), declarantKeyPair.getPrivate(), declarantCert,
                List.of(caCert, declarantCert));
        String expectedHash = sha256Hex(signedPdf);

        SignatureValidationResult result = adapter.validate(signedPdf, SignatureFormat.PADES,
                expectedHash, "9005171234");

        assertThat(result.valid()).isTrue();
        // ЕГН-то трябва да дойде от сертификата на ПОДПИСАЛИЯ, не от първия в CMS-а.
        assertThat(result.signerIdentity()).isEqualTo("9005171234");
    }

    @Test
    void rejects_when_bytes_were_appended_after_the_declarant_signature() throws Exception {
        KeyPair keyPair = generateKeyPair();
        X509Certificate cert = generateCertificate(keyPair, "PNOBG-9005171234");
        byte[] signedPdf = sign(samplePdf(), keyPair.getPrivate(), cert);
        String expectedHash = sha256Hex(signedPdf);

        // Дописано СЛЕД подписването — крипто целостта и хешът на префикса остават наред,
        // но подписът вече не покрива файла докрай.
        byte[] suffix = "\n% dopisano po podpisa\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        byte[] appendedTo = new byte[signedPdf.length + suffix.length];
        System.arraycopy(signedPdf, 0, appendedTo, 0, signedPdf.length);
        System.arraycopy(suffix, 0, appendedTo, signedPdf.length, suffix.length);

        SignatureValidationResult result = adapter.validate(appendedTo, SignatureFormat.PADES,
                expectedHash, "9005171234");

        assertThat(result.valid()).isFalse();
        assertThat(result.failureReason()).isEqualTo("След подписването декларацията е била допълнително променена.");
    }

    @Test
    void rejects_a_self_signed_certificate_with_the_right_national_id() throws Exception {
        KeyPair keys = generateKeyPair();
        String subject = subject("PNOBG-9005171234");

        assertUntrusted(keys, issue(subject, keys, subject, keys, false, 365), List.of());
    }

    @Test
    void rejects_an_issuer_that_only_copies_the_name_of_a_trusted_one() throws Exception {
        KeyPair fakeCa = generateKeyPair();
        X509Certificate fakeRoot = issue("CN=Test QTSP Root", fakeCa, "CN=Test QTSP Root", fakeCa, true, 365);
        KeyPair keys = generateKeyPair();

        // Фалшивият root е вграден в подписа — вграденото не бива да става доверено.
        assertUntrusted(keys, issue(subject("PNOBG-9005171234"), keys, "CN=Test QTSP Root", fakeCa, false, 365),
                List.of(fakeRoot));
    }

    @Test
    void rejects_a_certificate_issued_by_the_holder_of_an_ordinary_trusted_certificate() throws Exception {
        // Притежател на истински КЕП "издава" с него сертификат на чуждо ЕГН.
        KeyPair holder = generateKeyPair();
        X509Certificate holderCert = issue("CN=Holder", holder, "CN=Test QTSP Root", CA_KEYS, false, 365);
        KeyPair keys = generateKeyPair();

        assertUntrusted(keys, issue(subject("PNOBG-9005171234"), keys, "CN=Holder", holder, false, 365), List.of(holderCert));
    }

    @Test
    void accepts_an_issuing_ca_embedded_in_the_signature_when_it_chains_to_a_trusted_root() throws Exception {
        KeyPair issuing = generateKeyPair();
        X509Certificate issuingCert = issue("CN=Test Issuing CA", issuing, "CN=Test QTSP Root", CA_KEYS, true, 365);
        KeyPair keys = generateKeyPair();
        X509Certificate cert = issue(subject("PNOBG-9005171234"), keys, "CN=Test Issuing CA", issuing, false, 365);
        byte[] signedPdf = sign(samplePdf(), keys.getPrivate(), cert, List.of(issuingCert, cert));

        assertThat(adapter.validate(signedPdf, SignatureFormat.PADES, sha256Hex(signedPdf), "9005171234").valid()).isTrue();
    }

    @Test
    void rejects_an_expired_certificate_with_its_own_message() throws Exception {
        KeyPair keys = generateKeyPair();
        X509Certificate cert = issue(subject("PNOBG-9005171234"), keys, "CN=Test QTSP Root", CA_KEYS, false, -1);
        byte[] signedPdf = sign(samplePdf(), keys.getPrivate(), cert);

        SignatureValidationResult result = adapter.validate(signedPdf, SignatureFormat.PADES, sha256Hex(signedPdf), "9005171234");

        assertThat(result.valid()).isFalse();
        assertThat(result.failureReason()).contains("изтекъл");
    }

    @Test
    void the_shipped_bundle_of_bulgarian_providers_is_on_the_classpath_and_loads() {
        // Без доверени root-ове конструкторът отказва — приложението не бива да тръгне така.
        new PadesSignatureValidationAdapter(false, new QtspCertificates(false, new ClassPathResource("qtsp/trusted-qtsp-bundle.pem")));
        assertThatThrownBy(() -> new PadesSignatureValidationAdapter(false, new QtspCertificates(false, new ByteArrayResource(new byte[0]))))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void a_revoked_certificate_is_rejected_and_a_good_one_accepted(@TempDir Path dir) throws Exception {
        KeyPair keys = generateKeyPair();
        Path crl = dir.resolve("test.crl");
        X509Certificate cert = issueWithCrl(keys, crl);
        byte[] signedPdf = sign(samplePdf(), keys.getPrivate(), cert);

        writeCrl(crl, null);
        assertThat(validateWithRevocation(signedPdf).valid()).isTrue();

        // Друг файл — JDK-то кешира CRL по адрес.
        Path revokedCrl = dir.resolve("revoked.crl");
        X509Certificate revoked = issueWithCrl(keys, revokedCrl);
        writeCrl(revokedCrl, revoked);
        byte[] signedWithRevoked = sign(samplePdf(), keys.getPrivate(), revoked);
        SignatureValidationResult result = validateWithRevocation(signedWithRevoked);
        assertThat(result.valid()).isFalse();
        assertThat(result.failureReason()).contains("отменен");
        // Изключената проверка го приема — затова е важно да е включена в production.
        assertThat(adapter.validate(signedWithRevoked, SignatureFormat.PADES, sha256Hex(signedWithRevoked),
                "9005171234").valid()).isTrue();
    }

    @Test
    void an_unreachable_provider_is_an_error_to_retry_not_an_invalid_signature(@TempDir Path dir) throws Exception {
        KeyPair keys = generateKeyPair();
        byte[] signedPdf = sign(samplePdf(), keys.getPrivate(), issueWithCrl(keys, dir.resolve("missing.crl")));

        assertThatThrownBy(() -> validateWithRevocation(signedPdf))
                .isInstanceOf(DomainException.class).hasMessageContaining("Опитайте отново");
    }

    private static SignatureValidationResult validateWithRevocation(byte[] signedPdf) throws Exception {
        return new PadesSignatureValidationAdapter(false, new QtspCertificates(true, pem(CA_CERT)))
                .validate(signedPdf, SignatureFormat.PADES, sha256Hex(signedPdf), "9005171234");
    }

    private static X509Certificate issueWithCrl(KeyPair keys, Path crl) throws Exception {
        Instant now = Instant.now();
        X509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(new X500Name("CN=Test QTSP Root"),
                new BigInteger(64, new SecureRandom()), Date.from(now.minus(1, ChronoUnit.DAYS)),
                Date.from(now.plus(1, ChronoUnit.DAYS)), new X500Name(subject("PNOBG-9005171234")), keys.getPublic());
        builder.addExtension(Extension.cRLDistributionPoints, false, new CRLDistPoint(new DistributionPoint[]{
                new DistributionPoint(new DistributionPointName(new GeneralNames(new GeneralName(
                        GeneralName.uniformResourceIdentifier, crl.toUri().toString()))), null, null)}));
        return new JcaX509CertificateConverter().setProvider("BC").getCertificate(builder.build(
                new JcaContentSignerBuilder("SHA256withRSA").setProvider("BC").build(CA_KEYS.getPrivate())));
    }

    private static void writeCrl(Path file, X509Certificate revoked) throws Exception {
        Date now = new Date();
        X509v2CRLBuilder crl = new X509v2CRLBuilder(new X500Name("CN=Test QTSP Root"), now);
        crl.setNextUpdate(Date.from(now.toInstant().plus(1, ChronoUnit.DAYS)));
        if (revoked != null) {
            crl.addCRLEntry(revoked.getSerialNumber(), now, CRLReason.keyCompromise);
        }
        Files.write(file, crl.build(new JcaContentSignerBuilder("SHA256withRSA").setProvider("BC")
                .build(CA_KEYS.getPrivate())).getEncoded());
    }

    /** Отказва се и с изключена ЕГН проверка — тя не изключва доверието към издателя. */
    private void assertUntrusted(KeyPair keys, X509Certificate cert, List<X509Certificate> embedded) throws Exception {
        List<X509Certificate> inCms = new ArrayList<>(embedded);
        inCms.add(cert);
        byte[] signedPdf = sign(samplePdf(), keys.getPrivate(), cert, inCms);
        for (var validator : List.of(adapter, new PadesSignatureValidationAdapter(true, new QtspCertificates(false, pem(CA_CERT))))) {
            SignatureValidationResult result = validator.validate(signedPdf, SignatureFormat.PADES,
                    sha256Hex(signedPdf), "9005171234");
            assertThat(result.valid()).isFalse();
            assertThat(result.failureReason()).contains("доверен доставчик");
        }
    }

    @Test
    void rejects_when_no_signature_present() {
        SignatureValidationResult result = adapter.validate(new byte[]{1, 2, 3}, SignatureFormat.PADES,
                "irrelevant", "9005171234");

        assertThat(result.valid()).isFalse();
    }

    @Test
    void rejects_an_old_signature_of_the_declarant_replayed_over_unrelated_bytes() throws Exception {
        KeyPair sealKeys = generateKeyPair();
        byte[] sealed = sign(samplePdf(), sealKeys.getPrivate(), generateCertificate(sealKeys, "INSTITUTIONAL-SEAL-001"));
        KeyPair victim = generateKeyPair();
        X509Certificate victimCert = generateCertificate(victim, "PNOBG-9005171234");
        // Стар detached подпис на жертвата върху несвързано съдържание — нападателят има само него.
        byte[] unrelated = "Несвързан документ, подписан някога".getBytes(StandardCharsets.UTF_8);
        byte[] oldCms = signContent(new ByteArrayInputStream(unrelated), victim.getPrivate(), victimCert, List.of(victimCert));

        byte[] forged = appendForgedSignature(sealed, unrelated, (offset, total) ->
                new int[]{offset - unrelated.length, unrelated.length, total, 0}, content -> oldCms);

        assertThat(adapter.validate(forged, SignatureFormat.PADES, sha256Hex(sealed), "9005171234").valid()).isFalse();
    }

    @Test
    void rejects_when_the_byte_range_gap_is_not_the_contents_of_that_signature() throws Exception {
        KeyPair sealKeys = generateKeyPair();
        byte[] sealed = sign(samplePdf(), sealKeys.getPrivate(), generateCertificate(sealKeys, "INSTITUTIONAL-SEAL-001"));
        KeyPair keys = generateKeyPair();
        X509Certificate cert = generateCertificate(keys, "PNOBG-9005171234");

        // Покрива файла от начало до край, но изключеният участък е извън речника на подписа.
        byte[] forged = appendForgedSignature(sealed, new byte[0], (offset, total) -> new int[]{0, offset, total, 0},
                content -> signContent(new ByteArrayInputStream(content), keys.getPrivate(), cert, List.of(cert)));

        assertThat(adapter.validate(forged, SignatureFormat.PADES, sha256Hex(sealed), "9005171234").valid()).isFalse();
    }

    @Test
    void a_document_timestamp_after_the_signature_is_cut_off_and_the_declaration_accepted() throws Exception {
        byte[] sealed = sealed();
        byte[] signed = signedByDeclarant(sealed);

        // LTA: данни за проверка (/DSS), печат, а при подновяване — още един печат.
        byte[] timestamped = timestamp(timestamp(appendToCatalog(signed)));

        assertThat(adapter.validate(timestamped, SignatureFormat.PADES, sha256Hex(sealed), "9005171234").valid()).isFalse();
        byte[] revision = adapter.signedRevision(timestamped);
        assertThat(revision).isEqualTo(signed);
        assertThat(adapter.validate(revision, SignatureFormat.PADES, sha256Hex(sealed), "9005171234").valid()).isTrue();
    }

    @Test
    void a_timestamp_before_the_declarant_signature_stays_and_is_not_taken_for_the_seal() throws Exception {
        byte[] sealed = sealed();
        byte[] signed = signedByDeclarant(timestamp(sealed));

        assertThat(adapter.signedRevision(signed)).isEqualTo(signed);
        assertThat(adapter.validate(signed, SignatureFormat.PADES, sha256Hex(sealed), "9005171234").valid()).isTrue();
    }

    @Test
    void only_a_trailing_timestamp_is_cut_off() throws Exception {
        byte[] signed = signedByDeclarant(sealed());
        // Дописано без печат, дописано след печата, само печат без подпис, не-PDF — както са дошли.
        byte[] changed = appendToCatalog(signed);
        byte[] changedAfterTimestamp = appendToCatalog(timestamp(signed));
        byte[] onlyTimestamp = timestamp(samplePdf());
        byte[] notPdf = {1, 2, 3};
        for (byte[] document : List.of(signed, changed, changedAfterTimestamp, onlyTimestamp, notPdf)) {
            assertThat(adapter.signedRevision(document)).isEqualTo(document);
        }
    }

    private static byte[] sealed() throws Exception {
        KeyPair keys = generateKeyPair();
        return sign(samplePdf(), keys.getPrivate(), generateCertificate(keys, "INSTITUTIONAL-SEAL-001"));
    }

    private static byte[] signedByDeclarant(byte[] pdf) throws Exception {
        KeyPair keys = generateKeyPair();
        return sign(pdf, keys.getPrivate(), generateCertificate(keys, "PNOBG-9005171234"));
    }

    /** Съдържанието на печата е обикновен CMS — адаптерът не го чете, само го разпознава. */
    private static byte[] timestamp(byte[] pdf) throws Exception {
        KeyPair keys = generateKeyPair();
        X509Certificate cert = generateCertificate(keys, "TSA");
        PDSignature signature = new PDSignature();
        signature.setType(COSName.DOC_TIME_STAMP);
        signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
        signature.setSubFilter(COSName.getPDFName("ETSI.RFC3161"));
        return sign(pdf, signature, keys.getPrivate(), cert, List.of(cert));
    }

    private static byte[] appendToCatalog(byte[] pdf) throws Exception {
        try (PDDocument document = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            var catalog = document.getDocumentCatalog().getCOSObject();
            catalog.setItem(COSName.getPDFName("DSS"), new org.apache.pdfbox.cos.COSDictionary());
            catalog.setNeedToBeUpdated(true);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.saveIncremental(out);
            return out.toByteArray();
        }
    }

    /**
     * Ръчна инкрементална добавка: ново поле за подпис с {@code /Contents<00>}, а истинският CMS стои
     * в края на файла (след {@code beforeCms}), където ще го сочи подправеният {@code /ByteRange}.
     */
    private static byte[] appendForgedSignature(byte[] sealed, byte[] beforeCms,
                                                BiFunction<Integer, Integer, int[]> byteRange,
                                                UnaryOperator<byte[]> cms) throws Exception {
        String text = new String(sealed, StandardCharsets.ISO_8859_1);
        int size = Integer.parseInt(lastMatch(text, "/Size (\\d+)"));
        int rootNumber = Integer.parseInt(lastMatch(text, "/Root (\\d+) 0 R"));
        long previousXref = Long.parseLong(lastMatch(text, "startxref\\s+(\\d+)"));
        String catalog;
        try (PDDocument document = org.apache.pdfbox.Loader.loadPDF(sealed)) {
            var cos = document.getDocumentCatalog().getCOSObject();
            var fields = document.getDocumentCatalog().getAcroForm().getCOSObject().getCOSArray(COSName.FIELDS);
            long sealField = ((COSObject) fields.get(0)).getKey().getNumber();
            long pages = ((COSObject) cos.getItem(COSName.PAGES)).getKey().getNumber();
            catalog = "<</Type/Catalog/Pages " + pages + " 0 R/AcroForm<</SigFlags 3/Fields[" + sealField + " 0 R "
                    + (size + 1) + " 0 R]>>>>";
        }
        String placeholder = "[0000000000 0000000000 0000000000 0000000000]";
        StringBuilder update = new StringBuilder("\n");
        int sigOffset = sealed.length + update.length();
        update.append(size + " 0 obj\n<</Type/Sig/Filter/Adobe.PPKLite/SubFilter/adbe.pkcs7.detached/ByteRange "
                + placeholder + "/Contents<00>>>\nendobj\n");
        int fieldOffset = sealed.length + update.length();
        update.append((size + 1) + " 0 obj\n<</FT/Sig/T(x)/V " + size + " 0 R>>\nendobj\n");
        int catalogOffset = sealed.length + update.length();
        update.append(rootNumber + " 0 obj\n" + catalog + "\nendobj\n");
        int xref = sealed.length + update.length();
        update.append("xref\n" + rootNumber + " 1\n" + String.format("%010d 00000 n \n", catalogOffset)
                + size + " 2\n" + String.format("%010d 00000 n \n%010d 00000 n \n", sigOffset, fieldOffset)
                + "trailer\n<</Size " + (size + 2) + "/Root " + rootNumber + " 0 R/Prev " + previousXref
                + ">>\nstartxref\n" + xref + "\n%%EOF\n");

        int hexLength = 16 * 1024;
        int offset = sealed.length + update.length() + beforeCms.length;
        int total = offset + hexLength + 2;
        int[] range = byteRange.apply(offset, total);
        int at = update.indexOf(placeholder);
        update.replace(at, at + placeholder.length(),
                String.format("[%010d %010d %010d %010d]", range[0], range[1], range[2], range[3]));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(sealed);
        out.write(update.toString().getBytes(StandardCharsets.ISO_8859_1));
        out.write(beforeCms);
        byte[] head = out.toByteArray();
        byte[] covered = Arrays.copyOfRange(head, range[0], range[0] + range[1]);
        String hex = HexFormat.of().formatHex(cms.apply(covered));
        out.write(("<" + hex + "0".repeat(hexLength - hex.length()) + ">").getBytes(StandardCharsets.US_ASCII));
        return out.toByteArray();
    }

    private static String lastMatch(String text, String regex) {
        var matcher = Pattern.compile(regex).matcher(text);
        String found = null;
        while (matcher.find()) {
            found = matcher.group(1);
        }
        return found;
    }

    private static byte[] samplePdf() throws Exception {
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage(PDRectangle.A4));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] sign(byte[] unsignedPdf, PrivateKey privateKey, X509Certificate cert) throws Exception {
        return sign(unsignedPdf, privateKey, cert, List.of(cert));
    }

    /**
     * @param certStoreContents какво влиза в CMS-а като сертификати — реалните български КЕП
     *                          вграждат цялата верига, не само сертификата на подписалия.
     */
    private static byte[] sign(byte[] unsignedPdf, PrivateKey privateKey, X509Certificate cert,
                               List<X509Certificate> certStoreContents) throws Exception {
        PDSignature signature = new PDSignature();
        signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
        signature.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
        signature.setSignDate(Calendar.getInstance());
        return sign(unsignedPdf, signature, privateKey, cert, certStoreContents);
    }

    private static byte[] sign(byte[] pdf, PDSignature signature, PrivateKey privateKey, X509Certificate cert,
                               List<X509Certificate> certStoreContents) throws Exception {
        try (PDDocument document = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            SignatureOptions options = new SignatureOptions();
            options.setPreferredSignatureSize(16 * 1024);
            SignatureInterface signer = content -> signContent(content, privateKey, cert, certStoreContents);
            document.addSignature(signature, signer, options);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.saveIncremental(out);
            return out.toByteArray();
        }
    }

    private static byte[] signContent(InputStream content, PrivateKey privateKey, X509Certificate cert,
                                      List<X509Certificate> certStoreContents) {
        try {
            CMSTypedData signedContent = new CMSProcessableByteArray(content.readAllBytes());
            CMSSignedDataGenerator generator = new CMSSignedDataGenerator();
            ContentSigner contentSigner = new JcaContentSignerBuilder("SHA256withRSA").setProvider("BC").build(privateKey);
            generator.addSignerInfoGenerator(new JcaSignerInfoGeneratorBuilder(
                    new JcaDigestCalculatorProviderBuilder().setProvider("BC").build())
                    .build(contentSigner, cert));
            generator.addCertificates(new JcaCertStore(certStoreContents));
            return generator.generate(signedContent, false).getEncoded();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA", "BC");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Сертификат, издаден от доверения тестов доставчик. */
    private static X509Certificate generateCertificate(KeyPair keyPair, String serialNumberAttr) {
        return issue(subject(serialNumberAttr), keyPair, "CN=Test QTSP Root", CA_KEYS, false, 365);
    }

    private static String subject(String serialNumberAttr) {
        return "CN=Тестов КЕП, SERIALNUMBER=" + serialNumberAttr + ", C=BG";
    }

    /** @param validDays отрицателно → вече изтекъл сертификат */
    private static X509Certificate issue(String subject, KeyPair subjectKeys, String issuer, KeyPair issuerKeys,
                                         boolean ca, int validDays) {
        try {
            Instant now = Instant.now();
            X509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                    new X500Name(issuer), new BigInteger(64, new SecureRandom()),
                    Date.from(now.minus(validDays < 0 ? 365 : 0, ChronoUnit.DAYS)), Date.from(now.plus(validDays, ChronoUnit.DAYS)),
                    new X500Name(subject), subjectKeys.getPublic());
            if (ca) {
                builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(true));
            }
            ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA").setProvider("BC").build(issuerKeys.getPrivate());
            return new JcaX509CertificateConverter().setProvider("BC").getCertificate(builder.build(signer));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static Resource pem(X509Certificate certificate) {
        try {
            return new ByteArrayResource(("-----BEGIN CERTIFICATE-----\n"
                    + Base64.getMimeEncoder().encodeToString(certificate.getEncoded())
                    + "\n-----END CERTIFICATE-----\n").getBytes(StandardCharsets.US_ASCII));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sha256Hex(byte[] data) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }
}
