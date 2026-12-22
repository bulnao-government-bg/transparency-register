package bg.bulnao.trbg.m06.domain;

import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/**
 * Удостоверение за вписани обстоятелства с възможност за електронна проверка
 * (чл. 1, ал. 1, т. 1 от Наредбата; чл. 52б, ал. 1, т. 4 ЗЕУ) — снимка на
 * публичните обстоятелства към момента на издаване, независима от по-късни
 * промени в партидата (проверимо и след промяна/заличаване).
 *
 * <p>{@code registryRecordId} захранва "издай отново само ако данните са се променили"
 * (виж {@code CertificateService#issueForDownload}) — намира последното удостоверение на
 * тази партида, за да го сравни със сегашния snapshot. {@code document} е генерираният PDF
 * (Приложение А дизайн) — генерира се само веднъж на издаване, не при всяко сваляне.
 */
public record CertificateOfRegistration(UUID verificationCode, Instant issuedAt, PublicRegistryEntry snapshot,
                                         RegistryIdentifier registryRecordId, byte[] document) {
}
