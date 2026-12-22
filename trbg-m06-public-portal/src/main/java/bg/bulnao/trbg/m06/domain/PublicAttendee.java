package bg.bulnao.trbg.m06.domain;

import java.util.Optional;

/** Публичен изглед на присъствал на среща — БЕЗ е-поща (раздел 9 от архитектурния документ). */
public record PublicAttendee(String fullName, Optional<String> legalEntityName, Optional<String> registrationNumber) {
}
