package bg.bulnao.trbg.m12.port.out;

import bg.bulnao.trbg.kernel.QualifiedTimestamp;

/**
 * Изходен порт към доверителна услуга за квалифицирани електронни времеви печати
 * (Регламент (ЕС) № 910/2014, RFC 3161). За dev/локална среда се ползва мок
 * реализация ({@code MockTimestampAuthorityAdapter}) — истинска доверителна услуга
 * се включва в техническото задание/при интеграция с доставчик.
 */
public interface TimestampAuthorityPort {

    QualifiedTimestamp issueTimestamp();
}
