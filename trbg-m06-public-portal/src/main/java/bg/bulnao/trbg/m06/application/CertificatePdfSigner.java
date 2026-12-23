package bg.bulnao.trbg.m06.application;

import bg.bulnao.trbg.kernel.DomainException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.visible.PDVisibleSignDesigner;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.visible.PDVisibleSigProperties;
import org.bouncycastle.asn1.ASN1InputStream;
import org.bouncycastle.asn1.cms.ContentInfo;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.CMSException;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.CMSTypedData;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.Security;
import java.security.cert.CertificateEncodingException;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

/**
 * Подпечатва генерирания PDF на удостоверението с реален PAdES (CMS/PKCS7) подпис, вграден в
 * истинско AcroForm signature поле с видима графична визия (не декоративна page-content кутия,
 * несвързана с подписа) — ползва временния self-signed сертификат ({@link SealCertificateProvider})
 * и {@code PDVisibleSignDesigner}/{@code PDVisibleSigProperties} (все още пълноценно поддържани в
 * PDFBox 3.0.3, проверено срещу самия jar — не deprecated хелпъри от 2.x туториали, каквито
 * можеха да изглеждат на пръв поглед). Подписът е "certifying" (DocMDP ниво 1 — "без промени") —
 * всяка последваща модификация на PDF-а го прави невалиден.
 */
class CertificatePdfSigner {

    static {
        Security.addProvider(new BouncyCastleProvider());
    }

    /** Правоъгълник на печата в mm — page-relative, СЪВПАДА 1:1 с координатите на .qr-block
     * в template.html (виж коментара там) — фиксирана позиция, симетрична спрямо центъра на
     * страницата вдясно от QR кода. */
    /** Съвпада 1:1 с размерите на certificate/seal-widget.html и позицията на .qr-block в
     * template.html — QR(20mm) + процеп(13mm) + печат(75mm) = 108mm, центрирани спрямо центъра
     * на 297mm страницата (148.5mm), симетрично около него. */
    private static final float SEAL_LEFT_MM = 127.5f;
    private static final float SEAL_BOTTOM_MM = 31f;
    private static final float SEAL_WIDTH_MM = 75f;
    private static final float SEAL_HEIGHT_MM = 20f;
    /** Височина на страницата (297mm×210mm landscape, виж {@code @page} в template.html) —
     * нужна за конверсия, тъй като {@link PDVisibleSignDesigner#yAxis(float)} измерва разстояние
     * от ГОРНИЯ край на страницата до ГОРНИЯ ръб на кутията (empирично установено — не PDF-ското
     * bottom-up y), докато xAxis/width/height отговарят директно на PDF точки. */
    private static final float PAGE_HEIGHT_MM = 210f;
    private static final float MM_TO_PT = 72f / 25.4f;
    private static final int PAGE_NUMBER = 1;

    private final SealCertificateProvider certificateProvider;

    CertificatePdfSigner(SealCertificateProvider certificateProvider) {
        this.certificateProvider = certificateProvider;
    }

    byte[] seal(byte[] unsignedPdf, byte[] sealImagePng) {
        try (PDDocument document = Loader.loadPDF(unsignedPdf)) {
            BufferedImage sealImage = ImageIO.read(new ByteArrayInputStream(sealImagePng));

            PDVisibleSignDesigner designer = new PDVisibleSignDesigner(document, sealImage, PAGE_NUMBER)
                    .xAxis(SEAL_LEFT_MM * MM_TO_PT)
                    .yAxis((PAGE_HEIGHT_MM - SEAL_BOTTOM_MM - SEAL_HEIGHT_MM) * MM_TO_PT)
                    .width(SEAL_WIDTH_MM * MM_TO_PT)
                    .height(SEAL_HEIGHT_MM * MM_TO_PT)
                    .signatureFieldName("institutional-seal");

            PDVisibleSigProperties signatureProperties = new PDVisibleSigProperties()
                    .signerName("Сметна палата на Република България")
                    .signatureReason("Официално удостоверение за вписване в Регистъра за прозрачност")
                    .page(PAGE_NUMBER - 1)
                    .visualSignEnabled(true)
                    .setPdVisibleSignature(designer);
            signatureProperties.buildSignature();

            PDSignature signature = new PDSignature();
            signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
            signature.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
            signature.setName("Сметна палата на Република България");
            signature.setSignDate(Calendar.getInstance());
            setCertifyingPermission(document, signature);

            SignatureOptions options = new SignatureOptions();
            options.setVisualSignature(signatureProperties);
            options.setPage(PAGE_NUMBER - 1);
            options.setPreferredSignatureSize(16 * 1024);

            document.addSignature(signature, this::signContent, options);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.saveIncremental(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new DomainException("Неуспешно подпечатване на удостоверението.", e);
        }
    }

    /** Подпечатан ли е документът със сегашния сертификат — след смяна на печата старите се издават наново. */
    boolean isSealedWithCurrentCertificate(byte[] pdf) {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            byte[] current = certificateProvider.certificate().getEncoded();
            for (PDSignature signature : document.getSignatureDictionaries()) {
                // През ASN1InputStream: подписът е допълнен с нули до запазеното място, а CMSSignedData(byte[]) ги отказва.
                CMSSignedData cms;
                try (ASN1InputStream in = new ASN1InputStream(signature.getContents())) {
                    cms = new CMSSignedData(ContentInfo.getInstance(in.readObject()));
                }
                for (X509CertificateHolder holder : cms.getCertificates().getMatches(null)) {
                    if (Arrays.equals(current, holder.getEncoded())) {
                        return true;
                    }
                }
            }
            return false;
        } catch (IOException | CMSException | CertificateEncodingException e) {
            return false;
        }
    }

    /** DocMDP ниво 1 ("не са позволени промени") — стандартната PDFBox рецепта за
     * "certifying signature": Reference/TransformMethod=DocMDP в самия signature dictionary,
     * плюс /Perms/DocMDP в document catalog-а, сочещ към същия dictionary. */
    private static void setCertifyingPermission(PDDocument document, PDSignature signature) {
        COSDictionary sigDict = signature.getCOSObject();

        COSDictionary transformParams = new COSDictionary();
        transformParams.setItem(COSName.TYPE, COSName.getPDFName("TransformParams"));
        transformParams.setInt(COSName.P, 1);
        transformParams.setName(COSName.V, "1.2");
        transformParams.setNeedToBeUpdated(true);

        COSDictionary referenceDict = new COSDictionary();
        referenceDict.setItem(COSName.TYPE, COSName.getPDFName("SigRef"));
        referenceDict.setItem("TransformMethod", COSName.getPDFName("DocMDP"));
        referenceDict.setItem("DigestMethod", COSName.getPDFName("SHA1"));
        referenceDict.setItem("TransformParams", transformParams);
        referenceDict.setNeedToBeUpdated(true);

        COSArray referenceArray = new COSArray();
        referenceArray.add(referenceDict);
        sigDict.setItem("Reference", referenceArray);
        referenceArray.setNeedToBeUpdated(true);

        COSDictionary catalogDict = document.getDocumentCatalog().getCOSObject();
        COSDictionary permsDict = new COSDictionary();
        catalogDict.setItem(COSName.PERMS, permsDict);
        permsDict.setItem(COSName.DOCMDP, sigDict);
        catalogDict.setNeedToBeUpdated(true);
        permsDict.setNeedToBeUpdated(true);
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
}
