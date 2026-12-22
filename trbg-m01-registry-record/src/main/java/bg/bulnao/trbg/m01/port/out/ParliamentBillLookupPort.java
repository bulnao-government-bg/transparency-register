package bg.bulnao.trbg.m01.port.out;

import java.util.Optional;

/**
 * Справка за законопроект от Народното събрание (parliament.bg) по сигнатура
 * (формат {@code NN-NNN-NN-X..X}, напр. {@code 51-554-01-179}) — за autofill на
 * "Допълнителна информация"/"Линк към страницата" при "Проекти на актове" с
 * {@code actType = SIGNNA} (ACTTYPE номенклатура, М11).
 *
 * <p>За разлика от по-ранния опит да се чете {@code parliament.bg/bg/bills} директно (SPA,
 * JS-рендиран, HTTP GET връща празна обвивка), реалната справка минава през официалното
 * {@code /api/v1/fn-bills} JSON API (документирано на parliament.bg/pub/api.html, секция
 * "Законодателство" → "Законопроекти търсене") — публично достъпно, без нужда от credentials.
 *
 * <p>Деградиран режим (М09 конвенция): недостъпност/грешка/непознат формат на отговора
 * връщат {@link Optional#empty()}, никога не хвърлят изключение — формата просто остава за
 * ръчно попълване на линка.
 */
public interface ParliamentBillLookupPort {

    Optional<ParliamentBillInfo> lookup(String signature);

    record ParliamentBillInfo(String title, String link) {
    }
}
