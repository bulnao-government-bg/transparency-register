package bg.bulnao.trbg.m12.port.out;

import bg.bulnao.trbg.kernel.QualifiedTimestamp;

/**
 * Изходен порт към доверителна услуга за квалифицирани електронни времеви печати
 * (Регламент (ЕС) № 910/2014, RFC 3161). {@code trbg.journal.timestamp-enabled} избира между
 * {@code NoTimestampAdapter} (без печат) и {@code MockTimestampAuthorityAdapter} (пробен);
 * реален доставчик още не е свързан.
 */
public interface TimestampAuthorityPort {

    QualifiedTimestamp issueTimestamp();
}
