package bg.bulnao.trbg.m10.domain;

import java.util.List;

/** Страница от списък с уведомления (най-новите първи). */
public record NotificationPage(List<Notification> items, long totalCount, int page, int size) {
}
