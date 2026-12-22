package bg.bulnao.trbg.m07.domain;

import java.util.List;

/**
 * Метаданни за набор от отворени данни (каталог по чл. 41г ЗДОИ и Наредбата за
 * стандартните условия за повторно използване на информация от обществения
 * сектор). {@code downloadPaths} са относителните URL адреси за всеки поддържан
 * формат — самите файлове се генерират при поискване, каталогът не съхранява копие.
 */
public record DatasetDescriptor(String code, String title, String description, String licenseCode,
                                 String updateFrequency, List<OpenDataFormat> formats,
                                 List<String> downloadPaths) {
}
