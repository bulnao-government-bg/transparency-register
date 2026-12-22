package bg.bulnao.trbg.m04.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m04.domain.Attendee;
import bg.bulnao.trbg.m04.domain.DraftActReference;
import bg.bulnao.trbg.m04.domain.Meeting;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m04.domain.OfficialAttendee;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import bg.bulnao.trbg.m11.port.in.ReadNomenclature;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class MeetingNotifierTest {

    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;

    private final SendNotification send = mock(SendNotification.class);
    private final FindRegistryRecord records = mock(FindRegistryRecord.class);
    private final MeetingNotifier notifier =
            new MeetingNotifier(send, records, mock(ReadNomenclature.class), "https://registar.example.bg");

    private final RegistryIdentifier recordId = RegistryIdentifier.generate();

    private void registeredRepresentative(String number, String declaredEmail) {
        Person person = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов");
        RegistryRecord record = RegistryRecord.restore(recordId, EntryType.NATURAL_PERSON,
                new NaturalPersonParticulars(person, declaredEmail, "+359888000000", Optional.empty()), null,
                List.of("09"), List.of("1400"),
                List.of(new bg.bulnao.trbg.m01.domain.DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п")),
                RegistrationStatus.REGISTERED, null, null, null, null);
        when(records.findByRegistrationNumber(number)).thenReturn(Optional.of(record));
    }

    private static Meeting meeting(List<Attendee> attendees) {
        return Meeting.restore(RegistryIdentifier.generate(), "7400", MeetingNumber.format(2026, 1), Optional.empty(),
                LocalDate.now().minusDays(1), List.of(new OfficialAttendee("Петър Петров", "министър")), attendees,
                "Тема", new DraftActReference(Optional.of("НС-1"), Optional.empty()), Optional.empty());
    }

    @Test
    void registered_emails_each_address_once_and_writes_the_representatives_inbox() {
        registeredRepresentative("RN-1", "IVAN@example.bg");
        Meeting m = meeting(List.of(
                new Attendee("Иван Иванов", "ivan@example.bg", Optional.empty(), Optional.of("RN-1")),
                new Attendee("Мария Георгиева", "maria@example.bg", Optional.empty(), Optional.empty())));

        notifier.registered(m, ACTOR);

        var target = Optional.<NotificationTarget>of(new NotificationTarget.ForRegistryRecord(recordId));
        verify(send).sendUsingTemplate(eq(target), eq(NotificationChannel.INTERNAL_INBOX), eq(Optional.empty()),
                eq("MEETING_REGISTERED"), anyMap(), eq(ACTOR));
        verify(send).sendUsingTemplate(eq(target), eq(NotificationChannel.EMAIL), eq(Optional.of("ivan@example.bg")),
                eq("MEETING_REGISTERED"), anyMap(), eq(ACTOR));
        verify(send).sendUsingTemplate(eq(Optional.empty()), eq(NotificationChannel.EMAIL),
                eq(Optional.of("maria@example.bg")), eq("MEETING_REGISTERED"), anyMap(), eq(ACTOR));
        verify(send, times(3)).sendUsingTemplate(any(), any(), any(), any(), anyMap(), any());
    }

    @Test
    void amended_notifies_current_attendees_and_tells_removed_ones_separately() {
        Attendee kept = new Attendee("Мария Георгиева", "maria@example.bg", Optional.empty(), Optional.empty());
        Attendee removed = new Attendee("Георги Петров", "Georgi@example.bg", Optional.empty(), Optional.empty());

        notifier.amended(meeting(List.of(kept)), List.of(kept, removed), ACTOR);

        verify(send).sendUsingTemplate(eq(Optional.empty()), eq(NotificationChannel.EMAIL),
                eq(Optional.of("maria@example.bg")), eq("MEETING_AMENDED"), anyMap(), eq(ACTOR));
        verify(send).sendUsingTemplate(eq(Optional.empty()), eq(NotificationChannel.EMAIL),
                eq(Optional.of("Georgi@example.bg")), eq("MEETING_ATTENDEE_REMOVED"), anyMap(), eq(ACTOR));
        verify(send, times(2)).sendUsingTemplate(any(), any(), any(), any(), anyMap(), any());
    }
}
