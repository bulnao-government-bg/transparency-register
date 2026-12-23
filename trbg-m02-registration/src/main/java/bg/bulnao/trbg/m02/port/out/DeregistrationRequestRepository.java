package bg.bulnao.trbg.m02.port.out;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m02.domain.DeregistrationRequest;

import java.util.List;
import java.util.Optional;

/** Заявленията за заличаване и техните документи (V57). */
public interface DeregistrationRequestRepository {

    void save(DeregistrationRequest request);

    Optional<DeregistrationRequest> findById(RegistryIdentifier id);

    /** Само номерът на партидата — без да зарежда заявлението (преди заключване). */
    Optional<RegistryIdentifier> findRecordId(RegistryIdentifier requestId);

    /** Последното заявление по партидата (в произволен статус). */
    Optional<DeregistrationRequest> findLatestByRecord(RegistryIdentifier registryRecordId);

    List<DeregistrationRequest> findByStatus(DeregistrationRequest.Status status);

    enum DocumentKind { SEAL, SIGNED_DECLARATION, AUTHORIZATION, ATTACHMENT }

    /** {@code signatureValid}/{@code failureReason} — само за {@code SIGNED_DECLARATION}. */
    record Document(String id, DocumentKind kind, String signerIdentifier, String label, String sha256,
                    Boolean signatureValid, String failureReason, java.time.Instant createdAt) {
    }

    /** Печатът (запечатаният PDF за подписване) за подписващ — по един на (заявление, подписващ). */
    Optional<SealedPdf> findSeal(RegistryIdentifier requestId, String signerIdentifier);

    void saveSeal(RegistryIdentifier requestId, String signerIdentifier, String sha256, byte[] pdf);

    record SealedPdf(String sha256, byte[] pdf, java.time.Instant createdAt) {
    }

    record NewDocument(DocumentKind kind, String signerIdentifier, String label, String sha256, byte[] content,
                       Boolean signatureValid, String failureReason) {
    }

    /** Заменя подадените документи (всичко без печатите) — при повторно подаване след указания. */
    void replaceSubmittedDocuments(RegistryIdentifier requestId, List<NewDocument> documents);

    List<Document> listSubmittedDocuments(RegistryIdentifier requestId);

    Optional<byte[]> downloadDocument(RegistryIdentifier requestId, String documentId);
}
