package bg.bulnao.trbg.m13.domain;

/**
 * Брой срещи на вписан представител на интереси за период — в подкрепа на
 * преценката по чл. 13, ал. 4 ЗППИ (съпоставяне на календарите).
 */
public record ContactCountReport(String registrationNumber, long meetingCount) {
}
