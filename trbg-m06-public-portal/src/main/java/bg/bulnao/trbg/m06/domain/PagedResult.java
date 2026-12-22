package bg.bulnao.trbg.m06.domain;

import java.util.List;

/**
 * Страница от резултати за публичните списъци (напр. разширеното търсене по
 * чл. 18, ал. 1 ЗППИ). {@code page} е 0-базиран; {@code totalElements} е броят
 * след прилагане на филтрите, преди изрязване на страницата.
 */
public record PagedResult<T>(List<T> content, long totalElements, int page, int size) {

    public static <T> PagedResult<T> of(List<T> all, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        // long аритметика — safePage*safeSize в int може да overflow-не до отрицателно
        // число за достатъчно голямо page (публичен, неавтентикиран ендпойнт — виж код
        // ревюто от 2026-09-05), водещо до subList(negative, ...) → IndexOutOfBoundsException.
        long fromLong = Math.min((long) safePage * safeSize, all.size());
        int from = (int) fromLong;
        int to = (int) Math.min(fromLong + safeSize, all.size());
        return new PagedResult<>(List.copyOf(all.subList(from, to)), all.size(), safePage, safeSize);
    }
}
