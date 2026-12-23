package bg.bulnao.trbg.m02.adapter.out.persistence;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m02.domain.DeclarantCapacity;
import bg.bulnao.trbg.m02.domain.Declaration;
import bg.bulnao.trbg.m02.domain.DeclarationAttachment;
import bg.bulnao.trbg.m02.domain.DeclarationSignature;
import bg.bulnao.trbg.m02.port.out.DeclarationRepository;
import bg.bulnao.trbg.m08.domain.SignatureFormat;
import bg.bulnao.trbg.m08.domain.SignatureValidationResult;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static bg.bulnao.trbg.m02.port.out.DeclarationRepository.StoredDocument.Kind.*;

@Component
class DeclarationRepositoryAdapter implements DeclarationRepository {

    private static final String SIG = "sig-";
    private static final String ATT = "att-";
    private static final String AUTH = "auth-";
    private static final String LEGACY = "legacy-";

    private final DeclarationJpaRepository jpaRepository;
    private final DeclarationSignatureJpaRepository signatureRepository;
    private final DeclarationAttachmentJpaRepository attachmentRepository;

    DeclarationRepositoryAdapter(DeclarationJpaRepository jpaRepository,
                                  DeclarationSignatureJpaRepository signatureRepository,
                                  DeclarationAttachmentJpaRepository attachmentRepository) {
        this.jpaRepository = jpaRepository;
        this.signatureRepository = signatureRepository;
        this.attachmentRepository = attachmentRepository;
    }

    @Override
    @Transactional
    public void save(Declaration declaration) {
        var result = declaration.validationResult();
        UUID declarationId = declaration.id().asUuid();
        jpaRepository.save(new DeclarationEntity(
                declarationId,
                declaration.registryRecordId().asUuid(),
                declaration.declarantFullName(),
                declaration.declarantNationalId(),
                declaration.capacity().name(),
                declaration.signatureFormat().name(),
                declaration.isAccepted(),
                result.signerIdentity(),
                result.signingTime(),
                result.failureReason(),
                declaration.submittedAt(),
                declaration.authorizationDocument().orElse(null),
                declaration.document().orElse(null)));
        // Подписите/приложенията сочат към реда на декларацията (FK) — той се записва първи.
        for (var s : declaration.signatures()) {
            var r = s.validationResult();
            signatureRepository.save(new DeclarationSignatureEntity(s.id().asUuid(), declarationId,
                    s.signerIdentifier(), s.signerFullName(), r.valid(), r.signerIdentity(), r.failureReason(),
                    s.document()));
        }
        for (var a : declaration.attachments()) {
            attachmentRepository.save(new DeclarationAttachmentEntity(a.id().asUuid(), declarationId,
                    a.description().orElse(null), a.document()));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Declaration> findLatestAccepted(RegistryIdentifier registryRecordId) {
        return jpaRepository.findFirstByRegistryRecordIdAndSignatureValidTrueOrderBySubmittedAtDesc(
                registryRecordId.asUuid()).map(this::toDomain);
    }

    private Declaration toDomain(DeclarationEntity d) {
        var signingTime = Objects.requireNonNullElse(d.getSigningTime(), d.getSubmittedAt());
        return new Declaration(RegistryIdentifier.of(d.getId().toString()),
                RegistryIdentifier.of(d.getRegistryRecordId().toString()),
                d.getDeclarantFullName(), d.getDeclarantNationalId(), DeclarantCapacity.valueOf(d.getCapacity()),
                SignatureFormat.valueOf(d.getSignatureFormat()),
                SignatureValidationResult.valid(Objects.requireNonNullElse(d.getSignerIdentity(), ""), signingTime),
                d.getSubmittedAt(),
                Optional.ofNullable(d.getAuthorizationDocument()).filter(DeclarationRepositoryAdapter::hasBytes),
                Optional.ofNullable(d.getDocument()).filter(DeclarationRepositoryAdapter::hasBytes),
                // Прието подаване = всички подписи са валидни (Declaration#isAccepted).
                signatureRepository.findByDeclarationId(d.getId()).stream()
                        .map(s -> new DeclarationSignature(RegistryIdentifier.of(s.getId().toString()),
                                s.getSignerIdentifier(), s.getSignerFullName(), SignatureValidationResult.valid(
                                        Objects.requireNonNullElse(s.getSignerIdentity(), ""), signingTime),
                                s.getDocument()))
                        .toList(),
                attachmentRepository.findByDeclarationId(d.getId()).stream()
                        .map(a -> new DeclarationAttachment(RegistryIdentifier.of(a.getId().toString()),
                                Optional.ofNullable(a.getDescription()), a.getDocument()))
                        .toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<StoredDocument> listLatestDocuments(RegistryIdentifier registryRecordId) {
        var latest = jpaRepository.findFirstByRegistryRecordIdAndSignatureValidTrueOrderBySubmittedAtDesc(
                registryRecordId.asUuid());
        if (latest.isEmpty()) {
            return List.of();
        }
        DeclarationEntity d = latest.get();
        List<StoredDocument> docs = new ArrayList<>();
        var signatures = signatureRepository.findByDeclarationId(d.getId());
        if (signatures.isEmpty()) {
            if (hasBytes(d.getDocument())) {
                docs.add(new StoredDocument(LEGACY + d.getId(), DECLARATION, d.getDeclarantFullName()));
            }
        } else {
            signatures.forEach(s -> docs.add(new StoredDocument(SIG + s.getId(), DECLARATION, s.getSignerFullName())));
        }
        if (hasBytes(d.getAuthorizationDocument())) {
            docs.add(new StoredDocument(AUTH + d.getId(), AUTHORIZATION, "Пълномощно"));
        }
        int n = 1;
        for (var a : attachmentRepository.findByDeclarationId(d.getId())) {
            String label = a.getDescription() != null && !a.getDescription().isBlank()
                    ? a.getDescription() : "Документ " + n;
            docs.add(new StoredDocument(ATT + a.getId(), ATTACHMENT, label));
            n++;
        }
        return docs;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<byte[]> findDocument(RegistryIdentifier registryRecordId, String documentId) {
        // Само документи на последното прието подаване на партидата — същото множество като listLatestDocuments.
        return listLatestDocuments(registryRecordId).stream()
                .anyMatch(doc -> doc.id().equals(documentId))
                ? loadBytes(documentId) : Optional.empty();
    }

    private Optional<byte[]> loadBytes(String documentId) {
        try {
            if (documentId.startsWith(SIG)) {
                return signatureRepository.findById(UUID.fromString(documentId.substring(SIG.length())))
                        .map(DeclarationSignatureEntity::getDocument);
            } else if (documentId.startsWith(ATT)) {
                return attachmentRepository.findById(UUID.fromString(documentId.substring(ATT.length())))
                        .map(DeclarationAttachmentEntity::getDocument);
            } else if (documentId.startsWith(AUTH)) {
                return jpaRepository.findById(UUID.fromString(documentId.substring(AUTH.length())))
                        .map(DeclarationEntity::getAuthorizationDocument);
            } else if (documentId.startsWith(LEGACY)) {
                return jpaRepository.findById(UUID.fromString(documentId.substring(LEGACY.length())))
                        .map(DeclarationEntity::getDocument);
            }
        } catch (IllegalArgumentException e) {
            // невалиден UUID в идентификатора — няма такъв документ
        }
        return Optional.empty();
    }

    private static boolean hasBytes(byte[] bytes) {
        return bytes != null && bytes.length > 0;
    }
}
