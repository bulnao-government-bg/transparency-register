package bg.bulnao.trbg.m13.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Среща, вписана извън 3-дневния срок от провеждането ѝ (чл. 9, ал. 1 от
 * Наредбата) — различно от 3-дневния прозорец за корекции по чл. 10, ал. 3
 * (М04.MeetingService.CORRECTION_WINDOW_DAYS), който тече от регистрацията, не от
 * датата на самата среща.
 */
public record LateMeetingReport(String meetingNumber, String authorityBodyCode, LocalDate meetingDate,
                                 Instant recordedAt, Duration delay) {
}
