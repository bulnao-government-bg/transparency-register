package bg.bulnao.trbg.m07.port.in;

import bg.bulnao.trbg.m07.domain.ExportedDataset;
import bg.bulnao.trbg.m07.domain.OpenDataFormat;

/**
 * Обемно/машинночетимо предоставяне на публичните проекции на М06 (чл. 18, ал. 1
 * ЗППИ; чл. 41а-41з ЗДОИ). Изчислява се при поискване — не поддържа собствено копие.
 */
public interface ExportOpenData {

    ExportedDataset registryEntries(OpenDataFormat format);

    ExportedDataset meetings(OpenDataFormat format);
}
