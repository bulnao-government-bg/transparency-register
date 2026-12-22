package bg.bulnao.trbg.config;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindMyRegistryRecords;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m10.port.out.RegistryRecordAccessPort;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Реализация на М10 {@link RegistryRecordAccessPort}, закачена тук вместо в М01, за да НЕ
 * създаде кръгова зависимост М01↔М10 (М01 вече зависи от М10, за да праща известия) — trbg-app
 * е единственият модул, който вече зависи и от двата. Виж javadoc-а на порта.
 */
@Component
class RegistryRecordAccessAdapter implements RegistryRecordAccessPort {

    private final FindRegistryRecord findRegistryRecord;
    private final FindMyRegistryRecords findMyRegistryRecords;

    RegistryRecordAccessAdapter(FindRegistryRecord findRegistryRecord, FindMyRegistryRecords findMyRegistryRecords) {
        this.findRegistryRecord = findRegistryRecord;
        this.findMyRegistryRecords = findMyRegistryRecords;
    }

    @Override
    public boolean isAccessibleBy(RegistryIdentifier registryRecordId, UUID accountId, String personIdentifier) {
        return findRegistryRecord.findById(registryRecordId)
                .map(record -> record.isAccessibleBy(accountId, personIdentifier))
                .orElse(false);
    }

    @Override
    public List<RegistryIdentifier> accessibleRecordIds(UUID accountId, String personIdentifier) {
        return findMyRegistryRecords.findAccessibleBy(accountId, personIdentifier)
                .stream().map(RegistryRecord::id).toList();
    }
}
