package bg.bulnao.trbg.m13.port.in;

import bg.bulnao.trbg.m13.domain.AttendeeWithoutRegistrationNumber;
import bg.bulnao.trbg.m13.domain.ContactCountReport;

import java.time.LocalDate;
import java.util.List;

/** Справки в подкрепа на контролната дейност на СП по чл. 13, ал. 4 ЗППИ. */
public interface GenerateControlReports {

    /** Срещите с дата в периода, двата края включително. */
    List<ContactCountReport> contactCounts(LocalDate from, LocalDate to);

    List<AttendeeWithoutRegistrationNumber> attendeesWithoutRegistrationNumber();
}
