package bg.bulnao.trbg.m10.domain;

import bg.bulnao.trbg.kernel.DomainException;

import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Шаблон на съобщение с версия (раздел 4.10 от архитектурния документ).
 * Плейсхолдъри във вид {@code {{име}}}, заместват се от {@code NotificationService}.
 * Текущата версия е тук; предходните версии се пазят в журнала на М12
 * (всяко обновяване се журнализира като {@code TemplateUpdated}).
 *
 * <p>{@code description} и {@code allowedParams} идват от миграцията (кодът, който праща
 * шаблона, определя кои полета подава) — редакцията сменя само темата и текста.
 */
public record NotificationTemplate(String code, int version, String subjectTemplate, String bodyTemplate,
                                   Optional<String> description, List<String> allowedParams) {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([^}]*?)\\s*}}");

    public NotificationTemplate {
        description = description == null ? Optional.empty() : description;
        allowedParams = allowedParams == null ? List.of() : List.copyOf(allowedParams);
    }

    /** Нова версия с проверка: тема и текст непразни, темата на един ред (SMTP хедър),
     * само позволени плейсхолдъри (хваща правописни грешки като {@code {{meetingNumbr}}}). */
    public NotificationTemplate nextVersion(String newSubjectTemplate, String newBodyTemplate) {
        if (newSubjectTemplate == null || newSubjectTemplate.isBlank()
                || newBodyTemplate == null || newBodyTemplate.isBlank()) {
            throw new DomainException("Темата и текстът на шаблона са задължителни.");
        }
        if (newSubjectTemplate.contains("\n") || newSubjectTemplate.contains("\r")) {
            throw new DomainException("Темата трябва да е на един ред.");
        }
        TreeSet<String> unknown = new TreeSet<>();
        for (String text : List.of(newSubjectTemplate, newBodyTemplate)) {
            Matcher m = PLACEHOLDER.matcher(text);
            while (m.find()) {
                if (!allowedParams.contains(m.group(1))) {
                    unknown.add("{{" + m.group(1) + "}}");
                }
            }
        }
        if (!unknown.isEmpty()) {
            throw new DomainException("Непознати полета: " + String.join(", ", unknown)
                    + ". Позволени: " + (allowedParams.isEmpty() ? "няма"
                    : String.join(", ", allowedParams.stream().map(p -> "{{" + p + "}}").toList())) + ".");
        }
        return new NotificationTemplate(code, version + 1, newSubjectTemplate, newBodyTemplate, description, allowedParams);
    }
}
