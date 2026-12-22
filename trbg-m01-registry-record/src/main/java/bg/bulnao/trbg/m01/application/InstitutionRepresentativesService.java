package bg.bulnao.trbg.m01.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.Csv;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.EntryType;
import bg.bulnao.trbg.m01.domain.RegistrationNumber;
import bg.bulnao.trbg.m01.domain.RegistrationStatus;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.domain.event.InstitutionRepresentativesExported;
import bg.bulnao.trbg.m01.port.in.FindInstitutionRepresentatives;
import bg.bulnao.trbg.m01.port.out.RegistryRecordRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Виж {@link FindInstitutionRepresentatives}. */
@Service
public class InstitutionRepresentativesService implements FindInstitutionRepresentatives {

    private static final char SEP = ';';
    private static final String EOL = "\r\n";
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZoneId.of("Europe/Sofia"));

    private final RegistryRecordRepository repository;
    private final AppendJournalEntry journal;

    public InstitutionRepresentativesService(RegistryRecordRepository repository, AppendJournalEntry journal) {
        this.repository = repository;
        this.journal = journal;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Representative> list(String authorityBodyCode) {
        // ponytail: линейно сканиране на всички вписани, както М06. При много партиди да се смени
        // с jsonb заявка (area_of_interest_json->'items' ? :code).
        return repository.findByStatus(RegistrationStatus.REGISTERED).stream()
                .filter(r -> r.areaOfInterest().contains(authorityBodyCode))
                .map(InstitutionRepresentativesService::toRepresentative)
                .sorted(Comparator.comparing(Representative::registrationNumber))
                .toList();
    }

    @Override
    @Transactional
    public String exportCsv(String authorityBodyCode, UUID exportedByAccountId, Actor actor) {
        List<Representative> rows = list(authorityBodyCode);
        StringBuilder csv = new StringBuilder("﻿")
                .append(Csv.row(SEP, "Рег. №", "Вид", "Име / наименование", "Е-поща", "Вписан на")).append(EOL);
        for (Representative r : rows) {
            csv.append(Csv.row(SEP, r.registrationNumber(),
                    r.entryType() == EntryType.NATURAL_PERSON ? "Физическо лице" : "Юридическо лице",
                    r.name(), r.email(), r.registeredAt() == null ? "" : DATE.format(r.registeredAt()))).append(EOL);
        }
        var event = new InstitutionRepresentativesExported(UUID.randomUUID(), RegistryIdentifier.of(exportedByAccountId),
                Instant.now(), actor, authorityBodyCode, rows.size());
        journal.append(event, PayloadJson.serialize(new ExportedPayload(authorityBodyCode, rows.size(),
                rows.stream().map(Representative::registrationNumber).toList())));
        return csv.toString();
    }

    private record ExportedPayload(String authorityBodyCode, int recordCount, List<String> registrationNumbers) {
    }

    private static Representative toRepresentative(RegistryRecord r) {
        return new Representative(r.registrationNumber().map(RegistrationNumber::value).orElse(""), r.entryType(),
                r.particulars().displayName(), blankToNull(r.particulars().email()), r.registeredAt().orElse(null));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
