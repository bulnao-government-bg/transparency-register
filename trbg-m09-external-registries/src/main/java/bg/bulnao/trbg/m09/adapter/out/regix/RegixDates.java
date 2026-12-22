package bg.bulnao.trbg.m09.adapter.out.regix;

import java.time.LocalDate;

/** Толерантен парсер на дати от RegiX — приема {@code YYYY-MM-DD} и {@code YYYY-MM-DDThh:mm:ss…}. */
final class RegixDates {

    private RegixDates() {
    }

    static LocalDate parse(String value) {
        if (value == null || value.length() < 10) {
            return null;
        }
        try {
            return LocalDate.parse(value.substring(0, 10));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Дата на смърт, филтрирана за явно невалидни/sentinel стойности — RegiX
     * (особено регистърът на чужденците) връща плейсхолдъри като {@code 1900-01-01}
     * за живи лица. Погрешен {@code DECEASED} води до необратимо служебно
     * заличаване в М03, затова прагът е консервативен.
     *
     * @return {@code null}, ако датата липсва, е преди 1901 г., е преди рождената
     *         дата, или е в бъдещето
     */
    static LocalDate deathDate(String value, LocalDate birthDate) {
        LocalDate death = parse(value);
        if (death == null || death.getYear() <= 1900) {
            return null;
        }
        if (birthDate != null && death.isBefore(birthDate)) {
            return null;
        }
        if (death.isAfter(LocalDate.now().plusDays(1))) {
            return null;
        }
        return death;
    }
}
