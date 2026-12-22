package bg.bulnao.trbg.m13.domain;

import java.time.LocalDate;
import java.util.Map;

/**
 * Обобщена статистика за период — основата на годишния доклад на председателя
 * на СП до Народното събрание (чл. 19, ал. 2 ЗППИ, до 30 април).
 */
public record StatisticsReport(LocalDate from, LocalDate to, long submittedCount, long registeredCount,
                                long deregisteredCount, long meetingsRecordedCount,
                                Map<String, Long> meetingsByAuthorityBody) {
}
