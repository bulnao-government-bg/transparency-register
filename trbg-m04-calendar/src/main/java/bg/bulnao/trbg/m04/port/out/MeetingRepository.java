package bg.bulnao.trbg.m04.port.out;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.Meeting;
import bg.bulnao.trbg.m04.domain.MeetingNumber;

import java.util.List;
import java.util.Optional;

public interface MeetingRepository {

    void save(Meeting meeting);

    void delete(RegistryIdentifier id);

    Optional<Meeting> findById(RegistryIdentifier id);

    Optional<Meeting> findByMeetingNumber(MeetingNumber number);

    List<Meeting> findByPreviousMeetingNumber(MeetingNumber number);

    List<Meeting> findByAuthorityBodyCode(String authorityBodyCode);

    List<Meeting> findAll();
}
