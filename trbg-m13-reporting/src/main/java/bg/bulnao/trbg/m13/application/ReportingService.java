package bg.bulnao.trbg.m13.application;

import bg.bulnao.trbg.kernel.LegalDeadline;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m03.domain.ReviewQueueItem;
import bg.bulnao.trbg.m03.port.in.ListReviewQueue;
import bg.bulnao.trbg.m04.domain.Meeting;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import bg.bulnao.trbg.m13.domain.*;
import bg.bulnao.trbg.m13.port.in.GenerateControlReports;
import bg.bulnao.trbg.m13.port.in.GenerateStatisticsReport;
import bg.bulnao.trbg.m13.port.in.MonitorDeadlines;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.function.BinaryOperator;

/**
 * Изчислява отчетите при поискване, изцяло върху четящите портове на
 * М01/М03/М04/М12 — не поддържа собствено копие на данните (раздел 4.13:
 * "четене от проекциите и одитния журнал").
 */
@Service
public class ReportingService implements GenerateStatisticsReport, MonitorDeadlines, GenerateControlReports {

    private static final int MEETING_RECORDING_DAYS = 3;
    private static final String EVENT_UNDER_REVIEW = "RegistrationUnderReview";
    private static final String EVENT_REGISTERED = "RegistryRecordRegistered";
    private static final String EVENT_DEREGISTERED = "RegistryRecordDeregistered";
    private static final String EVENT_MEETING_REGISTERED = "MeetingRegistered";
    private static final String UNRESOLVED_AUTHORITY_BODY = "UNRESOLVED";
    private static final ZoneId SOFIA = ZoneId.of("Europe/Sofia");

    private final ListReviewQueue listReviewQueue;
    private final FindMeeting findMeeting;
    private final ReadJournal readJournal;

    public ReportingService(ListReviewQueue listReviewQueue, FindMeeting findMeeting, ReadJournal readJournal) {
        this.listReviewQueue = listReviewQueue;
        this.findMeeting = findMeeting;
        this.readJournal = readJournal;
    }

    @Override
    @Transactional(readOnly = true)
    public StatisticsReport generate(LocalDate periodFrom, LocalDate periodTo) {
        requireOrdered(periodFrom, periodTo);
        Instant from = periodFrom.atStartOfDay(SOFIA).toInstant();
        // Заявката в М12 включва и двете граници; микросекунда е точността на колоната.
        Instant to = periodTo.plusDays(1).atStartOfDay(SOFIA).toInstant().minus(1, ChronoUnit.MICROS);
        // Подадена = приета декларация: партидата или се вписва веднага, или отива за преглед. Първото от двете
        // събития се брои веднъж (без повторните подавания). RegistryRecordSubmitted е само създадена чернова.
        // ponytail: чете всички такива събития до края на периода; при бавен отчет — агрегираща заявка в М12.
        long submitted = readJournal.findByEventTypesAndOccurredAtBetween(
                        List.of(EVENT_UNDER_REVIEW, EVENT_REGISTERED), Instant.EPOCH, to).stream()
                .collect(Collectors.toMap(JournalRecord::aggregateId, JournalRecord::occurredAt,
                        BinaryOperator.minBy(Comparator.naturalOrder())))
                .values().stream().filter(first -> !first.isBefore(from)).count();
        long registered = readJournal.findByEventTypesAndOccurredAtBetween(List.of(EVENT_REGISTERED), from, to).size();
        long deregistered = readJournal.findByEventTypesAndOccurredAtBetween(List.of(EVENT_DEREGISTERED), from, to).size();

        List<JournalRecord> meetingEvents = readJournal.findByEventTypesAndOccurredAtBetween(
                List.of(EVENT_MEETING_REGISTERED), from, to);
        Map<String, Long> meetingsByAuthorityBody = new HashMap<>();
        for (JournalRecord event : meetingEvents) {
            // Записва под UNRESOLVED_AUTHORITY_BODY вместо тихо да пропусне събитието, ако
            // срещата вече не се намира (изтрита/суперсирана проекция) — иначе сборът на
            // разбивката по институция би бил по-малък от meetingEvents.size() и годишният
            // отчет към Парламента (чл. 19, ал. 2 ЗППИ) не би се равнявал (виж код ревюто от
            // 2026-09-05).
            String authorityBodyCode = findMeeting.findById(event.aggregateId())
                    .map(Meeting::authorityBodyCode)
                    .orElse(UNRESOLVED_AUTHORITY_BODY);
            meetingsByAuthorityBody.merge(authorityBodyCode, 1L, Long::sum);
        }

        return new StatisticsReport(periodFrom, periodTo, submitted, registered, deregistered, meetingEvents.size(), meetingsByAuthorityBody);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeadlineAlert> reviewDeadlines() {
        Instant now = Instant.now();
        List<DeadlineAlert> alerts = new java.util.ArrayList<>();
        for (ReviewQueueItem item : listReviewQueue.listAwaitingReview()) {
            alerts.add(toAlert(DeadlineAlert.KIND_UNDER_REVIEW, item, now));
        }
        for (ReviewQueueItem item : listReviewQueue.listAwaitingCorrections()) {
            alerts.add(toAlert(DeadlineAlert.KIND_CORRECTIONS_REQUESTED, item, now));
        }
        return alerts.stream().sorted(Comparator.comparing(DeadlineAlert::deadline)).toList();
    }

    private static DeadlineAlert toAlert(String kind, ReviewQueueItem item, Instant now) {
        return new DeadlineAlert(kind, item.registryRecordId().toString(), item.entryType().name(),
                item.deadline(), item.isOverdue(now));
    }

    @Override
    @Transactional(readOnly = true)
    public List<LateMeetingReport> lateMeetings() {
        List<LateMeetingReport> late = new java.util.ArrayList<>();
        for (Meeting meeting : findMeeting.findAll()) {
            recordedAt(meeting.id()).ifPresent(recordedAt -> {
                Instant deadline = LegalDeadline.endOf(meeting.meetingDate(), MEETING_RECORDING_DAYS);
                if (recordedAt.isAfter(deadline)) {
                    Duration delay = Duration.between(deadline, recordedAt);
                    late.add(new LateMeetingReport(meeting.meetingNumber().value(), meeting.authorityBodyCode(),
                            meeting.meetingDate(), recordedAt, delay));
                }
            });
        }
        return late;
    }

    private Optional<Instant> recordedAt(RegistryIdentifier meetingId) {
        return readJournal.readChain(meetingId).stream()
                .filter(e -> e.eventType().equals(EVENT_MEETING_REGISTERED))
                .map(JournalRecord::occurredAt)
                .max(Comparator.naturalOrder());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ContactCountReport> contactCounts(LocalDate from, LocalDate to) {
        requireOrdered(from, to);
        Map<String, Long> counts = new HashMap<>();
        for (Meeting meeting : findMeeting.findAll()) {
            if (meeting.meetingDate().isBefore(from) || meeting.meetingDate().isAfter(to)) {
                continue;
            }
            meeting.attendees().stream()
                    .map(a -> a.registrationNumber())
                    .flatMap(Optional::stream)
                    .distinct() // няколко души от едно дружество са една среща
                    .forEach(number -> counts.merge(number, 1L, Long::sum));
        }
        return counts.entrySet().stream()
                .map(e -> new ContactCountReport(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(ContactCountReport::meetingCount).reversed())
                .toList();
    }

    private static void requireOrdered(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new DomainException("Началната дата е след крайната.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<AttendeeWithoutRegistrationNumber> attendeesWithoutRegistrationNumber() {
        List<AttendeeWithoutRegistrationNumber> result = new java.util.ArrayList<>();
        for (Meeting meeting : findMeeting.findAll()) {
            meeting.attendees().stream()
                    .filter(a -> a.registrationNumber().isEmpty())
                    .forEach(a -> result.add(new AttendeeWithoutRegistrationNumber(
                            a.fullName(), a.legalEntityName().orElse(null), meeting.meetingNumber().value(),
                            meeting.meetingDate())));
        }
        return result;
    }
}
