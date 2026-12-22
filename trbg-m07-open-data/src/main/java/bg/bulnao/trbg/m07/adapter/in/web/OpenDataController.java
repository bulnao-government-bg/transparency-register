package bg.bulnao.trbg.m07.adapter.in.web;

import bg.bulnao.trbg.m07.domain.DatasetDescriptor;
import bg.bulnao.trbg.m07.domain.ExportedDataset;
import bg.bulnao.trbg.m07.domain.OpenDataFormat;
import bg.bulnao.trbg.m07.port.in.ExportOpenData;
import bg.bulnao.trbg.m07.port.in.ListOpenDatasets;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * Публичен API за отворени данни (чл. 41а-41з ЗДОИ) — обемно/машинночетимо
 * предоставяне на наборите, обявени в каталога. Без удостоверяване, без сесия.
 */
@RestController
@RequestMapping("/api/v1/open-data")
class OpenDataController {

    private final ListOpenDatasets listOpenDatasets;
    private final ExportOpenData exportOpenData;

    OpenDataController(ListOpenDatasets listOpenDatasets, ExportOpenData exportOpenData) {
        this.listOpenDatasets = listOpenDatasets;
        this.exportOpenData = exportOpenData;
    }

    @GetMapping("/catalog")
    ResponseEntity<List<DatasetDescriptor>> catalog() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .body(listOpenDatasets.catalog());
    }

    @GetMapping(value = "/registry-entries.json", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<byte[]> registryEntriesJson() {
        return download(exportOpenData.registryEntries(OpenDataFormat.JSON));
    }

    @GetMapping(value = "/registry-entries.csv", produces = "text/csv")
    ResponseEntity<byte[]> registryEntriesCsv() {
        return download(exportOpenData.registryEntries(OpenDataFormat.CSV));
    }

    @GetMapping(value = "/meetings.json", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<byte[]> meetingsJson() {
        return download(exportOpenData.meetings(OpenDataFormat.JSON));
    }

    @GetMapping(value = "/meetings.csv", produces = "text/csv")
    ResponseEntity<byte[]> meetingsCsv() {
        return download(exportOpenData.meetings(OpenDataFormat.CSV));
    }

    private static ResponseEntity<byte[]> download(ExportedDataset dataset) {
        // Наборът се пре-генерира при всяка заявка (пълна сериализация). 1-часов кеш —
        // reverse proxy/браузър обслужва повторните заявки, без амплификация при флууд.
        // ВАЖНО: подлежащите данни (М06 публичен снапшот) се обновяват на всеки ~60 сек,
        // не дневно — 24-часов TTL (предишна стойност) би направил нова регистрация/среща
        // невидима в отворените данни до 24ч, макар вече публично видима другаде (виж код
        // ревюто от 2026-09-05). 1ч е компромис между свежест и защита от флууд.
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .header(HttpHeaders.CONTENT_TYPE, dataset.contentType() + ";charset=UTF-8")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(dataset.fileName(), StandardCharsets.UTF_8).build().toString())
                .body(dataset.content().getBytes(StandardCharsets.UTF_8));
    }
}
