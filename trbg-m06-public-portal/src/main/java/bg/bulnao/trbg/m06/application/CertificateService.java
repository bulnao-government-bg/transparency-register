package bg.bulnao.trbg.m06.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.RegistrationNumber;
import bg.bulnao.trbg.m01.domain.RegistrationStatus;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m06.domain.CertificateContent;
import bg.bulnao.trbg.m06.domain.CertificateOfRegistration;
import bg.bulnao.trbg.m06.domain.PublicRegistryEntry;
import bg.bulnao.trbg.m06.domain.event.CertificateIssued;
import bg.bulnao.trbg.m06.port.in.IssueCertificate;
import bg.bulnao.trbg.m06.port.out.IssuedCertificateRepository;
import bg.bulnao.trbg.m06.port.out.RenderCertificatePdf;
import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.port.in.ReadNomenclature;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Издава удостоверение за вписани обстоятелства (чл. 1, ал. 1, т. 1 от
 * Наредбата) като снимка на публичните обстоятелства към момента — веднъж
 * издадено, удостоверението остава проверимо чрез кода си дори ако партидата
 * по-късно се промени или бъде заличена (снимката се пази отделно, не се
 * преизчислява при проверка).
 *
 * <p>Генерирането на PDF (Приложение А дизайн) е скъпата стъпка — затова се прави само
 * веднъж на реална промяна: ако последното издадено удостоверение на партидата има снимка,
 * идентична на сегашната, {@code issueFor} го връща непроменено (същия verification_code,
 * същия PDF), вместо да издаде ново. След смяна на електронния печат се издава ново.
 *
 * <p>Генерираният PDF носи реален PAdES подпис (виж {@link CertificatePdfSigner}) с временния
 * self-signed сертификат на институционалния електронен печат — визуалната печат-кутия в
 * шаблона е стилизирана да прилича на видим цифров подпис, но крипто покритието отдолу е
 * отделен, реален CMS подпис (огледално на декларациите, М02).
 */
@Service
public class CertificateService implements IssueCertificate {

    /** Само вписана партида — за заличена удостоверение не се издава (docs/deregistration.md, решение 10). */
    private static final Set<RegistrationStatus> ISSUABLE_STATUSES = EnumSet.of(RegistrationStatus.REGISTERED);
    private static final ZoneId SOFIA_ZONE = ZoneId.of("Europe/Sofia");
    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy 'г.'").withZone(SOFIA_ZONE);

    private final FindRegistryRecord findRegistryRecord;
    private final IssuedCertificateRepository repository;
    private final AppendJournalEntry journal;
    private final ReadJournal readJournal;
    private final ReadNomenclature readNomenclature;
    private final RenderCertificatePdf renderCertificatePdf;
    private final CertificatePdfSigner certificatePdfSigner;
    private final String publicBaseUrl;

    public CertificateService(FindRegistryRecord findRegistryRecord, IssuedCertificateRepository repository,
                               AppendJournalEntry journal, ReadJournal readJournal, ReadNomenclature readNomenclature,
                               RenderCertificatePdf renderCertificatePdf, SealCertificateProvider sealCertificateProvider,
                               @Value("${trbg.public.base-url}") String publicBaseUrl) {
        this.findRegistryRecord = findRegistryRecord;
        this.repository = repository;
        this.journal = journal;
        this.readJournal = readJournal;
        this.readNomenclature = readNomenclature;
        this.renderCertificatePdf = renderCertificatePdf;
        this.certificatePdfSigner = new CertificatePdfSigner(sealCertificateProvider);
        this.publicBaseUrl = publicBaseUrl;
    }

    @Override
    @Transactional
    public CertificateOfRegistration issue(String registrationNumber, Actor actor) {
        RegistryRecord record = findByRegistrationNumber(registrationNumber)
                .orElseThrow(() -> new DomainException("Няма публично вписана партида с номер " + registrationNumber));
        return issueFor(record, actor);
    }

    @Override
    @Transactional
    public CertificateOfRegistration issue(RegistryRecord record, Actor actor) {
        return issueFor(record, actor);
    }

    private CertificateOfRegistration issueFor(RegistryRecord record, Actor actor) {
        if (!ISSUABLE_STATUSES.contains(record.status())) {
            String registrationNumber = record.registrationNumber().map(RegistrationNumber::value).orElse("");
            throw new DomainException("Партида %s не е вписана — не може да се издаде удостоверение.".formatted(registrationNumber));
        }

        // "Последното удостоверение ли е актуално? ако не — издай" трябва да е атомарно до commit,
        // иначе две едновременни заявки подписват и журнализират две удостоверения.
        journal.lockChain(record.id());
        PublicRegistryEntry snapshot = PublicPortalService.toPublicEntry(record);
        Optional<CertificateOfRegistration> latest = repository.findLatestByRegistryRecordId(record.id());
        if (latest.isPresent() && latest.get().snapshot().withoutLifecycle().equals(snapshot.withoutLifecycle()) && latest.get().document() != null
                && certificatePdfSigner.isSealedWithCurrentCertificate(latest.get().document())) {
            return latest.get();
        }

        CertificateContent content = contentFor(record, snapshot);
        byte[] document = certificatePdfSigner.seal(
                renderCertificatePdf.render(content), renderCertificatePdf.renderSealWidgetImage(content));
        CertificateOfRegistration certificate =
                new CertificateOfRegistration(UUID.randomUUID(), Instant.now(), snapshot, record.id(), document);
        repository.save(certificate);

        var event = new CertificateIssued(UUID.randomUUID(), record.id(), Instant.now(), actor, certificate.verificationCode());
        journal.append(event, PayloadJson.serialize(snapshot));
        return certificate;
    }

    private CertificateContent contentFor(RegistryRecord record, PublicRegistryEntry snapshot) {
        String registrationNumber = snapshot.registrationNumber();
        String verifyUrl = publicBaseUrl + "/registry/" + registrationNumber;
        NomenclatureLookup nomenclature = new NomenclatureLookup(readNomenclature);
        return new CertificateContent(
                snapshot.name(),
                registrationNumber,
                DATE_FORMATTER.format(registrationDateOf(record.id())),
                DATE_FORMATTER.format(Instant.now()),
                nomenclature.describeAll(NomenclatureType.POLICYAREAS, snapshot.policyAreaCodes()),
                nomenclature.describeAll(NomenclatureType.AREAOFINTEREST, snapshot.areaOfInterestCodes()),
                verifyUrl);
    }

    /** "Дата на вписване" — партидата няма собствено поле за това (само {@code lastModifiedAt},
     * който напредва и след вписването), затова се извежда от журнала: моментът на ПЪРВОТО
     * {@code RegistryRecordRegistered} събитие за тази партида (има само едно на практика, но
     * взимаме най-ранното за сигурност). */
    private Instant registrationDateOf(RegistryIdentifier registryRecordId) {
        return readJournal.readChain(registryRecordId).stream()
                .filter(e -> "RegistryRecordRegistered".equals(e.eventType()))
                .min(Comparator.comparing(JournalRecord::occurredAt))
                .map(JournalRecord::occurredAt)
                .orElseGet(Instant::now);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CertificateOfRegistration> verify(UUID verificationCode) {
        return repository.findByVerificationCode(verificationCode);
    }

    private Optional<RegistryRecord> findByRegistrationNumber(String registrationNumber) {
        return ISSUABLE_STATUSES.stream()
                .flatMap(status -> findRegistryRecord.findByStatus(status).stream())
                .filter(r -> r.registrationNumber().map(RegistrationNumber::value).map(v -> v.equals(registrationNumber)).orElse(false))
                .findFirst();
    }
}
