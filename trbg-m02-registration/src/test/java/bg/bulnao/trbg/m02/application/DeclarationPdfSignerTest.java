package bg.bulnao.trbg.m02.application;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DeclarationPdfSignerTest {

    @Test
    void seals_pdf_with_embedded_signature_and_matching_hash(@TempDir Path tempDir) throws Exception {
        SealCertificateProvider certProvider = new SealCertificateProvider(
                tempDir.resolve("seal.p12").toString(), "test-password");
        DeclarationPdfSigner signer = new DeclarationPdfSigner(certProvider);

        byte[] unsignedPdf = samplePdf();
        DeclarationPdfSigner.SealedPdf sealed = signer.seal(unsignedPdf);

        assertThat(sealed.bytes()).isNotEmpty();
        assertThat(sealed.sha256Hash()).hasSize(64); // hex SHA-256

        // Верифицира, че резултатът наистина носи вграден подпис
        try (PDDocument document = Loader.loadPDF(sealed.bytes())) {
            List<org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature> signatures =
                    document.getSignatureDictionaries();
            assertThat(signatures).hasSize(1);
        }

        // Хешът трябва да е реално SHA-256 на върнатите байтове
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(sealed.bytes());
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) {
            hex.append(String.format("%02x", b));
        }
        assertThat(sealed.sha256Hash()).isEqualTo(hex.toString());
    }

    private static byte[] samplePdf() throws Exception {
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage(PDRectangle.A4));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }
}
