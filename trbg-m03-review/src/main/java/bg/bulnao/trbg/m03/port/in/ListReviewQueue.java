package bg.bulnao.trbg.m03.port.in;

import bg.bulnao.trbg.m03.domain.ReviewQueueItem;

import java.util.List;

/**
 * Работен списък на длъжностното лице по чл. 3 от Наредбата: партидите,
 * заявени чрез упълномощено лице (чл. 7, ал. 1) и все още неприключени.
 */
public interface ListReviewQueue {

    /** Партиди в "в процес на проверка" — чакат първо решение на служителя. */
    List<ReviewQueueItem> listAwaitingReview();

    /** Партиди с изпратени указания за отстраняване на нередовности (чл. 7, ал. 2) — чакат заявителя. */
    List<ReviewQueueItem> listAwaitingCorrections();
}
