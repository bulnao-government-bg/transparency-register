package bg.bulnao.trbg.m08.adapter.out.signature;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.domain.SignatureFormat;
import bg.bulnao.trbg.m08.domain.SignatureValidationResult;
import bg.bulnao.trbg.m08.port.out.QualifiedSignatureValidationPort;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.bouncycastle.asn1.ASN1InputStream;
import org.bouncycastle.asn1.cms.ContentInfo;
import org.bouncycastle.asn1.x500.RDN;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cms.CMSException;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.SignerInformationVerifier;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.OperatorCreationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.GeneralSecurityException;
import java.security.Security;
import java.security.cert.CertPath;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Реална крипто проверка на PAdES подпис, включително верига до доверен български доставчик на КЕП
 * ({@code deploy/nginx/trusted-qtsp-bundle.pem} — същият списък като за служебния вход). Дали
 * сертификатът е отменен (OCSP, резервно CRL) се проверява при {@code trbg.signature.revocation-check=true}.
 *
 * <p>Кой подпис кой е се определя по <b>покритие</b> ({@code /ByteRange[2] + /ByteRange[3]}),
 * не по позиция в списъка: инкременталното подписване само допълва файла, така че всеки
 * следващ подпис покрива строго повече байтове от предишния. Подписът с МИНИМАЛНО покритие
 * е най-ранният (нашият институционален печат), този с МАКСИМАЛНО — най-скорошният
 * (декларантският). Редът, върнат от {@code getSignatureDictionaries()}, зависи от обхождането
 * на AcroForm {@code /Fields} и не е гарантиран инвариант.
 *
 * <p>Декларантският {@code /ByteRange} трябва освен това да започва от байт 0, да изключва само
 * собствената си {@code /Contents} стойност и първата му част да включва цялата запечатана
 * декларация.
 *
 * <p>Проверява последователно (реда следва §3 от дизайн спецификацията): (1) CMS подписът
 * на декларантския подпис математически валидира срещу собствения си вграден сертификат —
 * сертификатът се избира по {@code SignerId} на подписващия, а не "първия в CMS-а" (реалните
 * български КЕП вграждат цялата верига, а редът в ASN.1 SET не е гарантиран), (2) хешът на
 * оригиналния запечатан документ — префиксът на качения файл, ограничен от {@code /ByteRange}-а
 * на институционалния (най-ранен) подпис — съвпада с {@code expectedContentHash} (доказва, че
 * основата Е нашата генерирана декларация, не друг файл; вижте коментара във validate(...) за
 * защо се ползва точно този префикс), (3) покритието на декларантския подпис стига до края на
 * качения файл — т.е. след подписването нищо не е дописвано, (4) ЕГН/ЛНЧ извлечено от
 * {@code Subject serialNumber} на сертификата на декларантския подпис (формат
 * {@code PNOBG-XXXXXXXXXX}, ETSI стандарт за български квалифицирани сертификати) съвпада с
 * декларирания {@code expectedDeclarantNationalId} — освен ако {@code trbg.signature.skip-egn-check}
 * не е {@code true} (само за dev/тест, виж полето {@link #skipEgnCheck}); (1)-(3) и проверката
 * на издателя остават задължителни независимо от тази настройка. Преди (4) сертификатът трябва да е в
 * срок и издаден от доверен доставчик — иначе самоподписан сертификат с чуждо ЕГН би минал.
 *
 * <p><b>Остатъчен, съзнателно приет риск:</b> (2) + (3) доказват, че оригиналните байтове на
 * запечатаната декларация са непроменен префикс и че след подписването нищо не е дописано, но
 * НЕ изключват напълно злонамерено конструирана инкрементална промяна ВЪТРЕ в подписания обхват,
 * предефинираща по-ранни PDF обекти (напр. съдържанието на страница). Виж "Отворени рискове" в
 * {@code docs/PROJECT_STATUS.md}.
 */
@Component
class PadesSignatureValidationAdapter implements QualifiedSignatureValidationPort {

    private static final Logger log = LoggerFactory.getLogger(PadesSignatureValidationAdapter.class);

    static {
        Security.addProvider(new BouncyCastleProvider());
    }

    /** {@code /SubFilter} на отделен времеви печат на документа (PAdES-LTA) — не е подпис на лице. */
    private static final String DOCUMENT_TIMESTAMP = "ETSI.RFC3161";

    private static final Pattern PNOBG_PATTERN = Pattern.compile("PNOBG-?(\\d{10})");

    /** Само за dev/тест — пропуска САМО проверката ЕГН/ЛНЧ-от-сертификат == декларатор,
     * когато тестерът няма реален КЕП с ЕГН, съвпадащо с тестовия акаунт. Default {@code false}
     * (задължителна проверка) — никога не сменяйте default стойността в production конфигурация. */
    private final boolean skipEgnCheck;

    private final QtspCertificates qtsp;

    PadesSignatureValidationAdapter(@Value("${trbg.signature.skip-egn-check:false}") boolean skipEgnCheck,
                                    QtspCertificates qtsp) {
        this.skipEgnCheck = skipEgnCheck;
        this.qtsp = qtsp;
        if (skipEgnCheck) {
            log.warn("trbg.signature.skip-egn-check=true — ЕГН/ЛНЧ проверката на подписа Е ИЗКЛЮЧЕНА. "
                    + "Само за dev/тест, никога в production.");
        }
    }

    @Override
    public byte[] signedRevision(byte[] document) {
        try (PDDocument pdDocument = load(document)) {
            long signedEnd = 0;
            long timestampEnd = 0;
            for (PDSignature signature : pdDocument.getSignatureDictionaries()) {
                int[] range = signature.getByteRange();
                if (range == null || range.length != 4) {
                    return document; // validate() ще го откаже със собствено съобщение
                }
                long end = (long) range[2] + range[3];
                if (DOCUMENT_TIMESTAMP.equals(signature.getSubFilter())) {
                    timestampEnd = Math.max(timestampEnd, end);
                } else {
                    signedEnd = Math.max(signedEnd, end);
                }
            }
            // Печатът не се проверява: и истински би могъл да е сложен върху променен файл, а отрязаното не се ползва.
            return signedEnd > 0 && signedEnd < timestampEnd && timestampEnd == document.length
                    ? Arrays.copyOf(document, (int) signedEnd) : document;
        } catch (IOException | RuntimeException e) {
            return document; // validate() ще го откаже и ще запише причината
        }
    }

    @Override
    public SignatureValidationResult validate(byte[] document, SignatureFormat format,
                                               String expectedContentHash, String expectedDeclarantNationalId) {
        Instant now = Instant.now();
        try (PDDocument pdDocument = load(document)) {
            List<PDSignature> signatures = pdDocument.getSignatureDictionaries();
            if (signatures.isEmpty()) {
                return SignatureValidationResult.invalid("unknown", now, "Липсва вграден подпис в документа.");
            }

            // Подписите се подреждат по покритие, не по позиция в списъка (виж javadoc-а):
            // инкременталната промяна само допълва файла, затова по-скорошният подпис винаги
            // покрива строго повече байтове.
            PDSignature declarantSignature = null;
            int minCoverage = Integer.MAX_VALUE;
            int maxCoverage = Integer.MIN_VALUE;
            for (PDSignature signature : signatures) {
                if (DOCUMENT_TIMESTAMP.equals(signature.getSubFilter())) {
                    continue; // печат преди подписа на декларатора; крайният е отрязан от signedRevision
                }
                int[] range = signature.getByteRange();
                if (range == null || range.length != 4) {
                    return SignatureValidationResult.invalid("unknown", now,
                            "Невалидна структура на подписа в документа.");
                }
                int coverage = range[2] + range[3];
                minCoverage = Math.min(minCoverage, coverage);
                if (coverage > maxCoverage) {
                    maxCoverage = coverage;
                    declarantSignature = signature;
                }
            }

            if (declarantSignature == null) {
                return SignatureValidationResult.invalid("unknown", now, "Липсва вграден подпис в документа.");
            }

            // Без това нападателят насочва /ByteRange към произволни байтове и "преиграва" стар
            // подпис на декларатора върху декларация, която той никога не е подписвал.
            int[] declarantRange = declarantSignature.getByteRange();
            boolean coversSealedDocument = maxCoverage == minCoverage || declarantRange[1] >= minCoverage;
            if (!excludesOnlyOwnContents(declarantSignature, document) || !coversSealedDocument) {
                return SignatureValidationResult.invalid("unknown", now,
                        "Подписът не обхваща цялата декларация.");
            }

            byte[] signedContent = declarantSignature.getSignedContent(document);
            byte[] cmsContents = declarantSignature.getContents(document);
            // /Contents е с фиксиран размер, допълнен с нули след CMS-а. BouncyCastle отказва данни след
            // края на ASN.1 структурата при подаване като byte[], затова се чете само първият обект.
            ContentInfo cms;
            try (ASN1InputStream in = new ASN1InputStream(cmsContents)) {
                cms = ContentInfo.getInstance(in.readObject());
            }
            CMSSignedData signedData = new CMSSignedData(new CMSProcessableByteArray(signedContent), cms);

            Collection<SignerInformation> signers = signedData.getSignerInfos().getSigners();
            if (signers.isEmpty()) {
                return SignatureValidationResult.invalid("unknown", now, "Липсва подписваща информация в подписа.");
            }
            SignerInformation signerInfo = signers.iterator().next();

            // Точно сертификатът на ТОЗИ подписващ (по SignerId), не "първият в CMS-а" —
            // реалните български КЕП вграждат цялата верига, а редът в ASN.1 SET-а не е
            // гарантиран, така че "първият" може да е междинен CA.
            Collection<X509CertificateHolder> certHolders =
                    signedData.getCertificates().getMatches(signerInfo.getSID());
            if (certHolders.isEmpty()) {
                return SignatureValidationResult.invalid("unknown", now, "Липсва сертификат в подписа.");
            }
            X509CertificateHolder certHolder = certHolders.iterator().next();
            X509Certificate certificate = new JcaX509CertificateConverter().setProvider("BC").getCertificate(certHolder);

            // Преди крипто проверката: BouncyCastle също отказва изтекъл сертификат, но като "невалиден подпис".
            try {
                certificate.checkValidity();
            } catch (CertificateExpiredException | CertificateNotYetValidException e) {
                return SignatureValidationResult.invalid("unknown", now,
                        "Сертификатът на подписалия е изтекъл или още не е валиден.");
            }

            SignerInformationVerifier verifier =
                    new JcaSimpleSignerInfoVerifierBuilder().setProvider("BC").build(certificate);
            boolean cryptoValid;
            try {
                cryptoValid = signerInfo.verify(verifier);
            } catch (CMSException e) {
                cryptoValid = false;
            }
            if (!cryptoValid) {
                return SignatureValidationResult.invalid("unknown", now, "Невалиден крипто подпис.");
            }

            // Оригиналната запечатана декларация (Task 7) е точен, непроменен префикс на
            // качения многократно подписан документ — инкременталното подписване само
            // добавя структура след нея, никога не пренаписва по-ранни байтове. Най-ранният
            // вграден подпис (минимално покритие) е нашият институционален печат; неговият
            // /ByteRange, замразен в момента на подписване, сочи точно докъде е стигал
            // документът тогава.
            byte[] originalSealedPrefix = Arrays.copyOfRange(document, 0, minCoverage);
            String actualHash = sha256Hex(originalSealedPrefix);
            if (!actualHash.equalsIgnoreCase(expectedContentHash)) {
                return SignatureValidationResult.invalid("unknown", now,
                        "Съдържанието на качения файл не съвпада с генерираната декларация.");
            }

            // Декларантският подпис трябва да покрива файла ДОКРАЙ — иначе след подписването
            // към документа е дописано нещо, което подписът не обхваща.
            if (maxCoverage != document.length) {
                return SignatureValidationResult.invalid("unknown", now,
                        "След подписването декларацията е била допълнително променена.");
            }

            List<X509Certificate> embedded = new ArrayList<>();
            for (X509CertificateHolder holder : signedData.getCertificates().getMatches(null)) {
                embedded.add(new JcaX509CertificateConverter().setProvider("BC").getCertificate(holder));
            }
            CertPath trustedPath = qtsp.pathToTrustedProvider(certificate, embedded);
            if (trustedPath == null) {
                return SignatureValidationResult.invalid("unknown", now,
                        "Сертификатът на подписалия не е издаден от доверен доставчик на КЕП.");
            }

            String signerNationalId = extractNationalId(certHolder);
            if (signerNationalId == null) {
                return SignatureValidationResult.invalid("unknown", now,
                        "Не може да се извлече ЕГН/ЛНЧ от сертификата на подписалия.");
            }
            if (!skipEgnCheck && !signerNationalId.equals(expectedDeclarantNationalId)) {
                return SignatureValidationResult.invalid(signerNationalId, now,
                        "ЕГН/ЛНЧ от сертификата на подписалия не съвпада с декларатора.");
            }

            // Последна: мрежова е, а адресите са от сертификата — питаме само след като издателят е доверен.
            if (qtsp.isRevoked(trustedPath)) {
                return SignatureValidationResult.invalid(signerNationalId, now, "Сертификатът на подписалия е отменен.");
            }

            return SignatureValidationResult.valid(signerNationalId, now);
        } catch (DomainException e) {
            throw e;
        } catch (IOException | CMSException | GeneralSecurityException | OperatorCreationException | RuntimeException e) {
            log.warn("Неуспешно четене на подписания документ", e);
            return SignatureValidationResult.invalid("unknown", now, "Неуспешно четене на подписания документ.");
        }
    }

    /** Документите ни са под 1 MB и разгънати — 50 MB е далеч над всяка истинска подписана декларация. */
    private static final long MAX_INFLATED_BYTES = 50L * 1024 * 1024;
    /** Филтри и шифроване, които биха скрили размера от {@link #requireReasonableSize}; програмите за КЕП не ги ползват. */
    private static final Pattern OPAQUE_STREAM = Pattern.compile(
            "/(?:LZWDecode|LZW|ASCIIHexDecode|AHx|ASCII85Decode|A85|RunLengthDecode|RL|Encrypt)(?=[\\s/\\[\\]<>(])");
    private static final Pattern NAME_ESCAPE = Pattern.compile("#([0-9A-Fa-f]{2})");

    /** Един по един: PDFBox разгъва служебните потоци изцяло в паметта още при отварянето. */
    private static synchronized PDDocument load(byte[] document) throws IOException {
        requireReasonableSize(document);
        return Loader.loadPDF(document);
    }

    /** Файл от 1,5 MB може да се разгъне до гигабайти — размерът се мери предварително, без да се пази резултатът.
     * Всеки „stream" се чете както в PDFBox (FlateFilterDecoderStream): без двубайтовата zlib заглавка.
     * ponytail: филтър, посочен чрез друг обект, не се разпознава — тогава остава ExitOnOutOfMemoryError. */
    private static void requireReasonableSize(byte[] document) throws IOException {
        String text = new String(document, StandardCharsets.ISO_8859_1);
        String names = NAME_ESCAPE.matcher(text).replaceAll(
                m -> Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1), 16))));
        if (OPAQUE_STREAM.matcher(names).find()) {
            throw new IOException("PDF с шифроване или необичайно кодиране не се приема.");
        }
        long total = 0;
        byte[] buffer = new byte[64 * 1024];
        Inflater inflater = new Inflater(true);
        try {
            for (int at = text.indexOf("stream"); at >= 0; at = text.indexOf("stream", at + 6)) {
                int start = at + 6;
                while (start < document.length && document[start] == ' ') {
                    start++;
                }
                if (start < document.length && document[start] == '\r') {
                    start++;
                }
                if (start < document.length && document[start] == '\n') {
                    start++;
                }
                start += 2;
                if (start >= document.length) {
                    break;
                }
                inflater.reset();
                inflater.setInput(document, start, document.length - start);
                try {
                    for (int n = inflater.inflate(buffer); n > 0; n = inflater.inflate(buffer)) {
                        total += n;
                        if (total > MAX_INFLATED_BYTES) {
                            throw new IOException("Разгънатият PDF надвишава допустимия размер.");
                        }
                    }
                } catch (DataFormatException e) {
                    // не е Flate поток (или свършва с повредени данни) — следващият
                }
            }
        } finally {
            inflater.end();
        }
    }

    /** {@code /ByteRange} започва от първия байт и изключва единствено {@code <hex>} стойността
     * на {@code /Contents} на същия подпис — всичко друго във файла до края на обхвата е подписано. */
    private static boolean excludesOnlyOwnContents(PDSignature signature, byte[] document) {
        int[] range = signature.getByteRange();
        int gapStart = range[1];
        int gapEnd = range[2];
        if (range[0] != 0 || gapStart <= 0 || gapEnd - gapStart < 2 || gapEnd > document.length
                || document[gapStart] != '<' || document[gapEnd - 1] != '>') {
            return false;
        }
        String hex = new String(document, gapStart + 1, gapEnd - gapStart - 2, StandardCharsets.US_ASCII)
                .replaceAll("\\s", "");
        return hex.length() % 2 == 0 && hex.matches("[0-9a-fA-F]*")
                && Arrays.equals(HexFormat.of().parseHex(hex), signature.getContents());
    }

    private static String extractNationalId(X509CertificateHolder certHolder) {
        X500Name subject = certHolder.getSubject();
        RDN[] serialNumberRdns = subject.getRDNs(BCStyle.SERIALNUMBER);
        for (RDN rdn : serialNumberRdns) {
            String value = rdn.getFirst().getValue().toString();
            Matcher matcher = PNOBG_PATTERN.matcher(value);
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        return null;
    }

    private static String sha256Hex(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
