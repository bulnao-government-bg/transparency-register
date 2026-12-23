package bg.bulnao.trbg.m02.adapter.out.persistence;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m02.domain.DeclarantCapacity;
import bg.bulnao.trbg.m02.domain.DeregistrationRequest;
import bg.bulnao.trbg.m02.port.out.DeregistrationRequestRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
class DeregistrationRequestRepositoryAdapter implements DeregistrationRequestRepository {

    private final DeregistrationRequestJpaRepository requests;
    private final DeregistrationDocumentJpaRepository documents;

    DeregistrationRequestRepositoryAdapter(DeregistrationRequestJpaRepository requests, DeregistrationDocumentJpaRepository documents) {
        this.requests = requests;
        this.documents = documents;
    }

    @Override
    public void save(DeregistrationRequest r) {
        requests.save(new DeregistrationRequestEntity(r.id().asUuid(), r.registryRecordId().asUuid(), r.status().name(),
                r.createdAt(), r.statusSince(), r.capacity().map(Enum::name).orElse(null),
                r.reviewNote().orElse(null), r.instructions().orElse(null), r.escalatedAt().orElse(null)));
    }

    @Override
    public Optional<DeregistrationRequest> findById(RegistryIdentifier id) {
        return requests.findById(id.asUuid()).map(DeregistrationRequestRepositoryAdapter::toDomain);
    }

    @Override
    public Optional<RegistryIdentifier> findRecordId(RegistryIdentifier requestId) {
        return requests.findRecordIdById(requestId.asUuid()).map(RegistryIdentifier::of);
    }

    @Override
    public Optional<DeregistrationRequest> findLatestByRecord(RegistryIdentifier registryRecordId) {
        return requests.findFirstByRegistryRecordIdOrderByCreatedAtDesc(registryRecordId.asUuid())
                .map(DeregistrationRequestRepositoryAdapter::toDomain);
    }

    @Override
    public List<DeregistrationRequest> findByStatus(DeregistrationRequest.Status status) {
        return requests.findByStatus(status.name()).stream().map(DeregistrationRequestRepositoryAdapter::toDomain).toList();
    }

    @Override
    public Optional<SealedPdf> findSeal(RegistryIdentifier requestId, String signerIdentifier) {
        return documents.findFirstByRequestIdAndKindAndSignerIdentifier(requestId.asUuid(), DocumentKind.SEAL.name(),
                signerIdentifier).map(e -> new SealedPdf(e.getSha256(), e.getContent(), e.getCreatedAt()));
    }

    @Override
    public void saveSeal(RegistryIdentifier requestId, String signerIdentifier, String sha256, byte[] pdf) {
        // Заменя остарял печат (партидата е променена след него); flush — уникалният индекс по печат.
        documents.findFirstByRequestIdAndKindAndSignerIdentifier(requestId.asUuid(), DocumentKind.SEAL.name(),
                signerIdentifier).ifPresent(old -> { documents.delete(old); documents.flush(); });
        documents.save(new DeregistrationDocumentEntity(UUID.randomUUID(), requestId.asUuid(), DocumentKind.SEAL.name(),
                signerIdentifier, null, sha256, pdf, null, null, Instant.now()));
    }

    @Override
    public void replaceSubmittedDocuments(RegistryIdentifier requestId, List<NewDocument> newDocuments) {
        // По-ранните подавания остават (доказателства) — показва се само последното, виж listSubmittedDocuments.
        Instant now = Instant.now();
        documents.saveAll(newDocuments.stream().map(d -> new DeregistrationDocumentEntity(UUID.randomUUID(),
                requestId.asUuid(), d.kind().name(), d.signerIdentifier(), d.label(), d.sha256(), d.content(),
                d.signatureValid(), d.failureReason(), now)).toList());
    }

    @Override
    public List<Document> listSubmittedDocuments(RegistryIdentifier requestId) {
        List<DeregistrationDocumentEntity> submitted = documents.findByRequestId(requestId.asUuid()).stream()
                .filter(e -> !DocumentKind.SEAL.name().equals(e.getKind())).toList();
        Instant latest = submitted.stream().map(DeregistrationDocumentEntity::getCreatedAt)
                .max(Comparator.naturalOrder()).orElse(null);
        return submitted.stream()
                .filter(e -> e.getCreatedAt().equals(latest))
                .sorted(Comparator.comparing(DeregistrationDocumentEntity::getKind)
                        .thenComparing(DeregistrationDocumentEntity::getCreatedAt))
                .map(e -> new Document(e.getId().toString(), DocumentKind.valueOf(e.getKind()), e.getSignerIdentifier(),
                        e.getLabel(), e.getSha256(), e.getSignatureValid(), e.getFailureReason(),
                        e.getCreatedAt()))
                .toList();
    }

    @Override
    public Optional<byte[]> downloadDocument(RegistryIdentifier requestId, String documentId) {
        UUID docId;
        try {
            docId = UUID.fromString(documentId);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        return documents.findById(docId)
                .filter(e -> e.getRequestId().equals(requestId.asUuid()))
                .map(DeregistrationDocumentEntity::getContent);
    }

    private static DeregistrationRequest toDomain(DeregistrationRequestEntity e) {
        return DeregistrationRequest.restore(RegistryIdentifier.of(e.getId()), RegistryIdentifier.of(e.getRegistryRecordId()),
                e.getCreatedAt(), DeregistrationRequest.Status.valueOf(e.getStatus()), e.getStatusSince(),
                e.getCapacity() == null ? null : DeclarantCapacity.valueOf(e.getCapacity()),
                e.getReviewNote(), e.getInstructions(), e.getEscalatedAt());
    }
}
