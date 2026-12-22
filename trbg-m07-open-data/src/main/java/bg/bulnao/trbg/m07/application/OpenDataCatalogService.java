package bg.bulnao.trbg.m07.application;

import bg.bulnao.trbg.m07.domain.DatasetDescriptor;
import bg.bulnao.trbg.m07.domain.OpenDataFormat;
import bg.bulnao.trbg.m07.port.in.ListOpenDatasets;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Статичен каталог на наборите от отворени данни, предоставяни в тази версия
 * (регистрови партиди, срещи от календара).
 *
 * <p>Данните са фактическа информация от публичен регистър БЕЗ обекти на авторско право
 * → по чл. 15 от Наредбата за стандартните условия за повторно използване на информация
 * от обществения сектор се предоставят под <b>CC0 1.0</b> („Без защитени авторски права").
 * Общите условия по чл. 14, ал. 4 (посочване на източника, отбелязване на промени) се
 * показват на страницата „Отворени данни". Точната формулировка на условията подлежи на
 * потвърждение от Сметната палата.
 */
@Service
public class OpenDataCatalogService implements ListOpenDatasets {

    private static final String LICENSE = "CC0 1.0";
    private static final List<OpenDataFormat> FORMATS = List.of(OpenDataFormat.JSON, OpenDataFormat.CSV);

    @Override
    public List<DatasetDescriptor> catalog() {
        return List.of(
                new DatasetDescriptor("registry-entries",
                        "Регистрови партиди",
                        "Публично видимите вписвания в регистъра за прозрачност (чл. 18, ал. 1 ЗППИ) — "
                                + "вписани и заличени представители на интереси, без лични данни по чл. 20 ЗППИ.",
                        LICENSE, "текущо (в рамките на час)", FORMATS,
                        List.of("/api/v1/open-data/registry-entries.json", "/api/v1/open-data/registry-entries.csv")),
                new DatasetDescriptor("meetings",
                        "Срещи от календара на органите по чл. 5",
                        "Протоколираните срещи между представители на интереси и органите на СП (чл. 6 от Наредбата).",
                        LICENSE, "текущо (в рамките на час)", FORMATS,
                        List.of("/api/v1/open-data/meetings.json", "/api/v1/open-data/meetings.csv")));
    }
}
