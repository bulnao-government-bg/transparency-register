package bg.bulnao.trbg.m02.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.LegalEntityParticulars;
import bg.bulnao.trbg.m01.domain.NaturalPersonParticulars;
import bg.bulnao.trbg.m01.domain.Person;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m02.domain.event.DeclarationSealed;
import bg.bulnao.trbg.m02.port.in.GenerateDeclarationPreview;
import bg.bulnao.trbg.m02.port.in.GetSigningRequirement;
import bg.bulnao.trbg.m02.port.out.DeclarationSealRepository;
import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.SigningInfo;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject;
import bg.bulnao.trbg.m11.port.in.ReadNomenclature;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Достъпът се проверява тук през {@link RegistryRecord#isAccessibleBy}, независимо от
 * ролево заключване на ниво SecurityConfig — огледално на
 * {@code SelfServiceCertificateController#requireAccess} (trbg-m06), по същата причина:
 * {@code FindRegistryRecord.findById} не е ownership-scoped на контролерно ниво.
 *
 * <p>Генерираният PDF носи реален PAdES подпис (виж {@link DeclarationPdfSigner}) с
 * временен self-signed сертификат ({@link SealCertificateProvider}). Печатът е по един на
 * (партида, подписващ) — пази се в {@link DeclarationSealRepository}, не върху партидата
 * (старите {@code sealed_declaration_*} полета не се четат).
 */
@Service
public class DeclarationPreviewService implements GenerateDeclarationPreview, GetSigningRequirement {

    private final FindRegistryRecord findRegistryRecord;
    private final ReadNomenclature readNomenclature;
    private final DeclarationSealRepository sealRepository;
    private final SealCertificateProvider certificateProvider;
    private final LookupRegistrySubject lookupRegistrySubject;
    private final AppendJournalEntry journal;
    private final TransactionTemplate tx;
    // ponytail: JVM-локален ключ по (партида, подписващ) — важи за една инстанция; при мащабиране е нужен
    // insert-if-absent в БД. Растежът е ограничен от броя подписващи.
    private final ConcurrentHashMap<String, Object> sealLocks = new ConcurrentHashMap<>();

    public DeclarationPreviewService(FindRegistryRecord findRegistryRecord, ReadNomenclature readNomenclature,
                                      DeclarationSealRepository sealRepository,
                                      SealCertificateProvider certificateProvider,
                                      LookupRegistrySubject lookupRegistrySubject, AppendJournalEntry journal,
                                      PlatformTransactionManager transactionManager) {
        this.tx = new TransactionTemplate(transactionManager);
        this.findRegistryRecord = findRegistryRecord;
        this.readNomenclature = readNomenclature;
        this.sealRepository = sealRepository;
        this.certificateProvider = certificateProvider;
        this.lookupRegistrySubject = lookupRegistrySubject;
        this.journal = journal;
    }

    @Override
    public byte[] generate(RegistryIdentifier id, UUID currentAccountId, String currentPersonIdentifier,
                           String signerIdentifier) {
        RegistryRecord record = accessible(id, currentAccountId, currentPersonIdentifier);
        requireSignable(record);
        Person signer = signers(record).stream()
                .filter(p -> p.identifier().equals(signerIdentifier)).findFirst()
                .orElseThrow(() -> new DomainException("Няма такъв представляващ в партидата."));
        // find→подпис→запис е атомарно: втора паралелна заявка получава СЪЩИЯ печат (подписът носи време).
        // Транзакцията е ВЪТРЕ в заключването: commit-ът настъпва преди освобождаване на ключа.
        synchronized (sealLocks.computeIfAbsent(id + "/" + signer.identifier(), k -> new Object())) {
            var existing = sealRepository.find(id, signer.identifier()).filter(seal -> !isStale(seal, record));
            if (existing.isPresent()) {
                return existing.get().document();
            }
            // Извън транзакцията: бавен PDF не бива да държи връзка с базата.
            byte[] unsignedPdf = DeclarationPdfRenderer.render(record, new NomenclatureLookup(readNomenclature), signer);
            DeclarationPdfSigner.SealedPdf sealed = new DeclarationPdfSigner(certificateProvider).seal(unsignedPdf);
            return tx.execute(status -> store(record, signer, sealed));
        }
    }

    private byte[] store(RegistryRecord record, Person signer, DeclarationPdfSigner.SealedPdf sealed) {
        RegistryIdentifier id = record.id();
        journal.lockChain(id); // паралелна промяна на данните изчаква — иначе старите биха минали за актуални
        DeclarationService.requireUnchanged(record, findRegistryRecord.findById(id));
        sealRepository.save(id, signer.identifier(), sealed.sha256Hash(), sealed.bytes());
        journal.append(new DeclarationSealed(UUID.randomUUID(), id, Instant.now(), Actor.AutomatedSystem.TRBG,
                        id, signer.identifier(), sealed.sha256Hash()),
                PayloadJson.serialize(new SealPayload(signer.identifier(), sealed.sha256Hash())));
        return sealed.bytes();
    }

    /** Печат отпреди последната промяна на партидата (указани нередовности, поправени данни) — декларацията се
     * генерира и подписва наново, както при заявлението за заличаване. */
    static boolean isStale(DeclarationSealRepository.Seal seal, RegistryRecord record) {
        return record.lastModifiedAt() != null && seal.sealedAt().isBefore(record.lastModifiedAt());
    }

    @Override
    public Requirement get(RegistryIdentifier id, UUID currentAccountId, String currentPersonIdentifier,
                           Actor actor) {
        RegistryRecord record = accessible(id, currentAccountId, currentPersonIdentifier);
        requireSignable(record);
        List<Signer> signers = signers(record).stream()
                .map(p -> new Signer(p.identifier(), p.identifierType(), p.fullName())).toList();
        if (!(record.particulars() instanceof LegalEntityParticulars lp)) {
            return new Requirement(signers, SigningRequirement.hint(SigningInfo.UNKNOWN, false));
        }
        SigningInfo info = SigningInfo.UNKNOWN;
        if ("BG".equalsIgnoreCase(lp.identity().registrationCountry())) {
            LookupContext ctx = LookupContext.registration(id, id.asUuid().toString(),
                    currentAccountId.toString());
            info = lookupRegistrySubject.checkEntityAlive(lp.identity().identifier(), ctx, actor).signing();
        }
        return new Requirement(signers, SigningRequirement.hint(info, true));
    }

    private RegistryRecord accessible(RegistryIdentifier id, UUID currentAccountId, String currentPersonIdentifier) {
        RegistryRecord record = findRegistryRecord.findById(id)
                .orElseThrow(() -> new DomainException("Няма партида с идентификатор " + id));
        if (!record.isAccessibleBy(currentAccountId, currentPersonIdentifier)) {
            throw new DomainException("Нямате права върху тази партида.");
        }
        return record;
    }

    /** Печат/изискване само докато вписването тече — иначе се пишат DeclarationSealed върху вписана партида. */
    private static void requireSignable(RegistryRecord record) {
        switch (record.status()) {
            case DRAFT, SUBMITTED, UNDER_REVIEW, CORRECTIONS_REQUESTED -> { }
            default -> throw new DomainException(
                    "Партидата не приема декларация в текущия си статус.");
        }
    }

    /** ФЛ — самото лице; ЮЛ — всички представляващи, без чуждестранните без ЕГН/ЛНЧ (вид OTHER),
     * освен ако няма нито един с ЕГН/ЛНЧ — тогава остават всички (иначе никой не би подписал). */
    static List<Person> signers(RegistryRecord record) {
        if (!(record.particulars() instanceof LegalEntityParticulars lp)) {
            return List.of(((NaturalPersonParticulars) record.particulars()).person());
        }
        List<Person> reps = lp.representatives();
        List<Person> withId = reps.stream().filter(r -> !"OTHER".equalsIgnoreCase(r.identifierType())).toList();
        return withId.isEmpty() ? reps : withId;
    }

    private record SealPayload(String signerIdentifier, String hash) {
    }
}
