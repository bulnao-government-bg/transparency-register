package bg.bulnao.trbg.m12.domain;

import java.util.List;

/** Една страница резултати от {@link JournalSearchCriteria} търсене. */
public record JournalSearchPage(List<JournalRecord> items, long totalCount, int page, int size) {
}
