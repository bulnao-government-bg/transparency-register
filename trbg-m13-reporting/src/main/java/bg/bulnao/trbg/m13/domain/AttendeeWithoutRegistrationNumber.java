package bg.bulnao.trbg.m13.domain;

import java.time.LocalDate;

/**
 * Присъствал на среща без регистрационен номер на представител на интереси —
 * "други присъствали" по чл. 10, ал. 1, т. 2, в подкрепа на контролната
 * дейност на СП (раздел 4.13 от архитектурния документ).
 *
 * <p>{@code legalEntityName} е обикновено nullable {@code String} (не
 * {@code Optional<String>}) — това е директно сериализираният outbound JSON
 * отговор на {@code ReportingController}, а {@code Optional} като поле на DTO,
 * пренасяно по мрежата, е неидиоматично/крехко в зависимост от Jackson
 * конфигурацията; единственият такъв случай в модула (виж код ревюто от
 * 2026-09-05). */
public record AttendeeWithoutRegistrationNumber(String fullName, String legalEntityName,
                                                  String meetingNumber, LocalDate meetingDate) {
}
