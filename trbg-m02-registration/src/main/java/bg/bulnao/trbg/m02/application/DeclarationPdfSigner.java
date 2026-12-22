package bg.bulnao.trbg.m02.application;

import bg.bulnao.trbg.kernel.DomainException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.CMSTypedData;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.Security;
import java.util.Calendar;
import java.util.List;

/**
 * Подпечатва генерирания PDF на декларацията с реален PAdES (CMS/PKCS7) подпис, ползвайки
 * временния self-signed сертификат ({@link SealCertificateProvider}) — виж
 * docs/superpowers/specs/2026-08-21-declaration-signing-verification-design.md, §2.
 * Визуалната печат-кутия (вече нарисувана от {@code DeclarationPdfRenderer}) остава
 * непроменена — този клас само добавя криптографското покритие под нея.
 */
class DeclarationPdfSigner {

    static {
        Security.addProvider(new BouncyCastleProvider());
    }

    private final SealCertificateProvider certificateProvider;

    DeclarationPdfSigner(SealCertificateProvider certificateProvider) {
        this.certificateProvider = certificateProvider;
    }

    record SealedPdf(byte[] bytes, String sha256Hash) {
    }

    SealedPdf seal(byte[] unsignedPdf) {
        try (PDDocument document = Loader.loadPDF(unsignedPdf)) {
            PDSignature signature = new PDSignature();
            signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
            signature.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
            signature.setName("Сметна палата на Република България");
            signature.setSignDate(Calendar.getInstance());

            SignatureOptions options = new SignatureOptions();
            options.setPreferredSignatureSize(16 * 1024);

            document.addSignature(signature, this::signContent, options);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.saveIncremental(out);
            byte[] sealedBytes = out.toByteArray();
            return new SealedPdf(sealedBytes, sha256Hex(sealedBytes));
        } catch (IOException e) {
            throw new DomainException("Неуспешно подпечатване на декларацията.", e);
        }
    }

    private byte[] signContent(InputStream content) {
        try {
            byte[] contentBytes = content.readAllBytes();
            CMSTypedData signedContent = new CMSProcessableByteArray(contentBytes);
            CMSSignedDataGenerator generator = new CMSSignedDataGenerator();
            ContentSigner contentSigner = new JcaContentSignerBuilder("SHA256withRSA")
                    .setProvider("BC").build(certificateProvider.privateKey());
            generator.addSignerInfoGenerator(new JcaSignerInfoGeneratorBuilder(
                    new JcaDigestCalculatorProviderBuilder().setProvider("BC").build())
                    .build(contentSigner, certificateProvider.certificate()));
            generator.addCertificates(new JcaCertStore(List.of(certificateProvider.certificate())));
            CMSSignedData signedData = generator.generate(signedContent, false);
            return signedData.getEncoded();
        } catch (Exception e) {
            throw new DomainException("Неуспешно генериране на CMS подпис: " + e.getMessage(), e);
        }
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
            throw new DomainException("Неуспешно хеширане на подпечатания PDF.", e);
        }
    }
}
