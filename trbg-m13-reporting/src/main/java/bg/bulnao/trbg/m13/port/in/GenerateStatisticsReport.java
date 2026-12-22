package bg.bulnao.trbg.m13.port.in;

import bg.bulnao.trbg.m13.domain.StatisticsReport;

import java.time.LocalDate;

/** Статистика за период (цели дни по софийско време, двата края включително) — годишният
 * доклад по чл. 19, ал. 2 ЗППИ. */
public interface GenerateStatisticsReport {

    StatisticsReport generate(LocalDate from, LocalDate to);
}
