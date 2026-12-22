package bg.bulnao.trbg.kernel;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * Срок в дни по Наредбата: денят на събитието не се брои, срокът изтича в края на последния ден
 * (софийско време), а ако той е събота или неделя — в края на следващия понеделник.
 */
// ponytail: официалните празници не се отчитат (решение от 2026-12-05); при нужда — списък с неработни дни тук.
public final class LegalDeadline {

    /** Срокът по чл. 7, ал. 1–3 от Наредбата — за произнасяне и за отстраняване на нередовности. */
    public static final int REVIEW_DAYS = 7;

    private static final ZoneId SOFIA = ZoneId.of("Europe/Sofia");

    private LegalDeadline() {
    }

    /** @return последният момент, в който срокът още тече. */
    public static Instant endOf(Instant from, int days) {
        return endOf(LocalDate.ofInstant(from, SOFIA), days);
    }

    public static Instant endOf(LocalDate from, int days) {
        LocalDate last = from.plusDays(days);
        while (last.getDayOfWeek() == DayOfWeek.SATURDAY || last.getDayOfWeek() == DayOfWeek.SUNDAY) {
            last = last.plusDays(1);
        }
        // микросекунда — точността на колоните в базата
        return last.plusDays(1).atStartOfDay(SOFIA).toInstant().minus(1, ChronoUnit.MICROS);
    }
}
