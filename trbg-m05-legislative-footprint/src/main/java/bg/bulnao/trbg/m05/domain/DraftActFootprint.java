package bg.bulnao.trbg.m05.domain;

import bg.bulnao.trbg.m04.domain.Meeting;

import java.util.List;

/**
 * Публичният "отпечатък" на проект на акт (чл. 9 ЗППИ; чл. 11 от Наредбата) —
 * проектът плюс всички свързани срещи, вече заредени от М04. Изгражда се тук
 * за удобство на бъдещия консуматор (М06/М07 — публичната визуализация),
 * без М05 да експонира собствен публичен ендпойнт извън системния периметър.
 */
public record DraftActFootprint(DraftAct draftAct, List<Meeting> meetings) {
}
