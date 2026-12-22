package bg.bulnao.trbg.m06.domain;

import bg.bulnao.trbg.kernel.DomainException;

import java.time.Instant;
import java.util.Objects;

/**
 * Информационна страница със статично съдържание (Политика за достъпност,
 * Нормативна уредба, ЧЗВ и т.н.) — редактируема през back-office, показвана
 * публично. Наборът страници е фиксиран (сеийднат в V31); през приложението се
 * променят само {@code title} и {@code bodyMarkdown}.
 */
public record ContentPage(String slug, String title, String bodyMarkdown, Instant updatedAt, String updatedBy) {

    public ContentPage {
        Objects.requireNonNull(slug, "slug");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(bodyMarkdown, "bodyMarkdown");
        Objects.requireNonNull(updatedAt, "updatedAt");
        Objects.requireNonNull(updatedBy, "updatedBy");
    }

    /** Прилага редакция на заглавие/съдържание; отхвърля празни стойности. */
    public ContentPage edited(String newTitle, String newBodyMarkdown, String editorName, Instant when) {
        if (newTitle == null || newTitle.isBlank()) {
            throw new DomainException("Заглавието не може да е празно.");
        }
        if (newBodyMarkdown == null || newBodyMarkdown.isBlank()) {
            throw new DomainException("Съдържанието не може да е празно.");
        }
        return new ContentPage(slug, newTitle.strip(), newBodyMarkdown, when, editorName);
    }
}
