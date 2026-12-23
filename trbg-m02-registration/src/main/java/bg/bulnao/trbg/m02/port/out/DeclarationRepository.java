package bg.bulnao.trbg.m02.port.out;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m02.domain.Declaration;

import java.util.List;
import java.util.Optional;

public interface DeclarationRepository {

    void save(Declaration declaration);

    /** Последното <b>прието</b> подаване с всичките му файлове. За стари подавания (преди V46) {@code signatures} е празен. */
    Optional<Declaration> findLatestAccepted(RegistryIdentifier registryRecordId);

    /** Документите от последното <b>прието</b> подаване: по една DECLARATION на подпис,
     * AUTHORIZATION (ако има) и ATTACHMENT-и. За стари подавания без подписи — една DECLARATION. */
    List<StoredDocument> listLatestDocuments(RegistryIdentifier registryRecordId);

    /** Байтовете на документ по {@link StoredDocument#id()} — само ако принадлежи на партидата. */
    Optional<byte[]> findDocument(RegistryIdentifier registryRecordId, String documentId);

    record StoredDocument(String id, Kind kind, String label) {
        public enum Kind { DECLARATION, AUTHORIZATION, ATTACHMENT }
    }
}
