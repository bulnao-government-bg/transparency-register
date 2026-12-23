package bg.bulnao.trbg.config;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m04.domain.CorrectionWindowExpiredException;
import tools.jackson.core.exc.StreamConstraintsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Общ обработчик на грешки за всички {@code /api/**} контролери.
 *
 * <p>Преди този клас нито {@link DomainException} (нарушение на бизнес правило —
 * напр. невалиден статусен преход, липсваща собственост върху партида), нито bean
 * validation грешките от {@code @Valid} на REST DTO-тата (виж
 * {@code RegistryRecordController}, анотациите по ekranRegistyr.xlsx) имаха изричен
 * {@code @ExceptionHandler} — падаха до generic-ия Spring Boot error body, който по
 * подразбиране НЕ включва {@code message} (`server.error.include-message` не е
 * зададен в application.yml), а фронтендът (trbg-web-public/src/api/client.js,
 * {@code ApiError}) чете точно {@code body.message} за показване на потребителя.
 * Резултатът досега: потребителят виждаше само генеричното "Заявката бе отхвърлена
 * (400/500)" вместо конкретната причина.
 *
 * <p>Всички случаи тук се мапват на HTTP 400 (грешка на клиента/въведените данни,
 * не на сървъра) с {@code message} поле, което фронтендът вече знае да покаже.
 */
@RestControllerAdvice
class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
    private static final Pattern CYRILLIC = Pattern.compile("\\p{IsCyrillic}");

    /** Имена на полетата в съобщенията; непознато поле се показва без име. */
    private static final Map<String, String> FIELD_LABELS = Map.ofEntries(
            Map.entry("identifierType", "Вид идентификатор"), Map.entry("identifier", "Идентификатор"),
            Map.entry("givenName", "Собствено име"), Map.entry("middleName", "Бащино име"),
            Map.entry("familyName", "Фамилия"), Map.entry("email", "Е-поща"), Map.entry("mobilePhone", "Телефон"),
            Map.entry("numPersons", "Брой лица"), Map.entry("policyAreas", "Сфери на дейност"),
            Map.entry("areaOfInterest", "Области на интерес"), Map.entry("draftActs", "Проекти на актове"),
            Map.entry("representatives", "Представители"), Map.entry("person", "Лице"),
            Map.entry("identity", "Юридическо лице"), Map.entry("registrationCountry", "Държава на регистрация"),
            Map.entry("registeringAuthorityName", "Регистриращ орган"), Map.entry("companyName", "Наименование"),
            Map.entry("actType", "Вид на акта"), Map.entry("actId", "Идентификатор на акта"),
            Map.entry("actLink", "Линк към акта"), Map.entry("actDescription", "Описание на акта"),
            Map.entry("publicationUrl", "Линк към акта"), Map.entry("meetingNumber", "Номер на среща"),
            Map.entry("type", "Вид"), Map.entry("code", "Код"), Map.entry("name", "Наименование"));

    @ExceptionHandler(DomainException.class)
    ResponseEntity<ErrorResponse> handleDomainException(DomainException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ErrorResponse(ex.getMessage(), List.of()));
    }

    /** Изтекъл 3-дневен прозорец за корекция на среща (чл. 10, ал. 3) — 409, не 400:
     * заявката е коректна, но конфликтира с текущото (заключено) състояние на ресурса.
     * По-специфичен от {@link #handleDomainException} — Spring избира него. */
    @ExceptionHandler(CorrectionWindowExpiredException.class)
    ResponseEntity<ErrorResponse> handleCorrectionWindowExpired(CorrectionWindowExpiredException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse(ex.getMessage(), List.of()));
    }

    /** Value object-ите по границата на API-то (напр. {@code MeetingNumber.of},
     * {@code RegistrationNumber.of}) хвърлят {@link IllegalArgumentException} при невалиден
     * формат на path/query параметър, подаден директно от клиента (напр.
     * {@code GET /api/v1/public/meetings/x/chain} — "x" не съвпада с "ГГ-NNNNNNC" или наследения "СР-ГГГГ-NNNNNN").
     * Без този handler това пада до generic Spring Boot 500 body + пълен stack trace в лога
     * за нещо, което си е обикновена невалидна заявка — мапва се на 400, като DomainException. */
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException ex) {
        String message = ex.getMessage();
        if (message == null || !CYRILLIC.matcher(message).find()) {
            // Съобщение от самата Java/библиотека („Invalid UUID string“) — за лога, не за потребителя.
            log.warn("Невалидна стойност в заявката", ex);
            message = "Невалидни данни в заявката.";
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ErrorResponse(message, List.of()));
    }

    /** Defense-in-depth: request DTO-та без {@code @Valid}/{@code @NotBlank} оставят
     * {@code Objects.requireNonNull(...)} в domain конструктора да хвърли необработен NPE
     * за пропуснато задължително поле (виж код ревюто от 2026-09-05 — независимо повтарящ
     * се пропуск в няколко контролера). Правилният фикс е анотиране на всяко такова DTO;
     * това само гарантира, че дори пропуснат случай дава чист 400, не generic 500 без
     * съобщение. */
    @ExceptionHandler(NullPointerException.class)
    ResponseEntity<ErrorResponse> handleNullPointer(NullPointerException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse("Невалидни или непълни данни в заявката.", List.of()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> handleValidationException(MethodArgumentNotValidException ex) {
        List<FieldErrorItem> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new FieldErrorItem(fe.getField(), describe(fe)))
                .toList();
        String message = fieldErrors.isEmpty()
                ? "Невалидни данни в заявката."
                : "Невалидни данни: " + String.join("; ", fieldErrors.stream().map(FieldErrorItem::message).toList());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ErrorResponse(message, fieldErrors));
    }

    private static String describe(FieldError fe) {
        String message = fe.getDefaultMessage() != null && !fe.isBindingFailure()
                ? fe.getDefaultMessage() : "невалидна стойност";
        String name = fe.getField().substring(fe.getField().lastIndexOf('.') + 1).replaceAll("\\[\\d+]$", "");
        String label = FIELD_LABELS.get(name);
        return label == null ? message : label + " — " + message;
    }

    /** Прихваща вкл. Jackson {@link StreamConstraintsException} ("String value length ... exceeds
     * the maximum allowed") — по подразбиране 20MB на JSON низ, удрян от base64-декларации/
     * пълномощни в тялото (виж {@code DeclarationController}/{@code AuthController}), защото
     * Spring Boot в тази версия няма YAML property за лимита (изисква
     * {@code Jackson2ObjectMapperBuilderCustomizer} бийн — извън обхвата тук, вижте
     * съобщението по-долу вместо това). */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorResponse> handleUnreadableMessage(HttpMessageNotReadableException ex) {
        String message = isTooLarge(ex)
                ? "Прикаченият файл е твърде голям — намалете размера му и опитайте отново."
                : "Невалидно тяло на заявката.";
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ErrorResponse(message, List.of()));
    }

    private static boolean isTooLarge(Throwable ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof StreamConstraintsException) {
                return true;
            }
        }
        return false;
    }

    /** {@code message} се чете директно от фронтенда; {@code fieldErrors} е за бъдещо field-by-field показване във формите. */
    record ErrorResponse(String message, List<FieldErrorItem> fieldErrors) {
    }

    record FieldErrorItem(String field, String message) {
    }
}
