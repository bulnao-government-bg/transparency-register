package bg.bulnao.trbg.m06.port.in;

import java.time.LocalDate;

/**
 * Критерии за публичния календар на орган по чл. 5 (комбинират се с И; {@code null} = без филтър).
 * {@code representative} — част от име/наименование на присъствал или точен рег. № на РИ;
 * {@code linked} — {@code true} само обвързаните с проект на акт, {@code false} само необвързаните;
 * {@code sort} — {@code date} (по подразбиране, най-новите първо), {@code dateAsc}, {@code number}, {@code topic}.
 */
public record MeetingSearchCriteria(String authorityBodyCode, LocalDate from, LocalDate to, String topic,
                                    String representative, Boolean linked, String sort) {
}
