package bg.bulnao.trbg.m08.port.out;

import bg.bulnao.trbg.m08.domain.SignatureFormat;
import bg.bulnao.trbg.m08.domain.SignatureValidationResult;

/**
 * Изходен порт към доверителна услуга за валидиране на квалифициран електронен
 * подпис по eIDAS (Регламент (ЕС) № 910/2014) — за декларацията по чл. 5, ал. 7
 * от Наредбата. Не хвърля изключение при невалиден подпис — връща резултат с
 * {@code valid = false}, за да могат извикващите да журнализират опита. Изключение:
 * ако доставчикът на КЕП не отговори дали сертификатът е отменен, хвърля
 * {@link bg.bulnao.trbg.kernel.DomainException} — подписът не е невалиден, подаването се повтаря.
 */
public interface QualifiedSignatureValidationPort {

    /**
     * Файлът точно както е бил след последния подпис на лице — без отделния времеви печат
     * ({@code /DocTimeStamp}, PAdES-LTA), който някои програми дописват след подписа. Проверява се и се
     * записва тази версия: дописаното след подписа не е подписано от декларатора. Файл, който не
     * завършва с такъв печат, се връща непроменен.
     */
    byte[] signedRevision(byte[] document);

    /**
     * @param document                     подписаният PDF (PAdES подписът е вграден в него)
     * @param expectedContentHash          SHA-256 (hex) на подпечатания PDF, какъвто е бил свален за подписване
     * @param expectedDeclarantNationalId  ЕГН/ЛНЧ на декларатора, за сравнение срещу сертификата на подписалия
     */
    SignatureValidationResult validate(byte[] document, SignatureFormat format,
                                        String expectedContentHash, String expectedDeclarantNationalId);
}
