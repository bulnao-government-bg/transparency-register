package bg.bulnao.trbg.m01.port.out;

import java.util.Optional;

/**
 * Справка за заглавието на обществена консултация от Портала за обществени консултации
 * (strategy.bg) по номер на консултацията (без "-K" суфикса) — за autofill на
 * "Допълнителна информация"/"Линк към страницата" при "Проекти на актове" с
 * {@code actType = NUMOK} (ACTTYPE номенклатура, М11).
 *
 * <p>За разлика от RegiX (М09) порта, strategy.bg е публично достъпен сайт без нужда от
 * credentials — но справката пак е "чужда система" по смисъла на деградиран режим:
 * недостъпност/грешка връща {@link Optional#empty()}, никога не хвърля изключение, за да
 * не блокира подаването на формата (полетата просто остават за ръчно попълване).
 */
public interface PublicConsultationLookupPort {

    Optional<PublicConsultationInfo> lookup(String consultationNumber);

    record PublicConsultationInfo(String title, String link) {
    }
}
