package bg.bulnao.trbg.m02.port.in;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m02.port.out.DeclarationRepository.StoredDocument;

import java.util.List;
import java.util.Optional;

/**
 * Документите от последното прието подаване на партидата (подписани декларации, пълномощно,
 * допълнителни документи) — за длъжностното лице в работния списък (М03). Само за вътрешните
 * роли — виж SecurityConfig.
 */
public interface ListDeclarationDocuments {

    List<StoredDocument> list(RegistryIdentifier registryRecordId);

    /** Empty, ако документът не принадлежи на последното прието подаване на тази партида. */
    Optional<byte[]> download(RegistryIdentifier registryRecordId, String documentId);
}
