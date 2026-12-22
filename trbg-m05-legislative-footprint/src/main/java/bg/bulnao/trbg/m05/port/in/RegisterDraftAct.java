package bg.bulnao.trbg.m05.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.util.Optional;

/**
 * Регистриране на проект на акт с вид (ACTTYPE номенклатура, М11) + идентификатор
 * (сигнатура от НС / № консултация от ПОК / друго, според вида) и хипервръзка към
 * публикацията (чл. 11, ал. 1 от Наредбата). {@code registeredByAuthorityBodyCode} е органът
 * по чл. 5 на извършителя — за институционалния списък (виж {@code FindDraftActs}).
 */
public interface RegisterDraftAct {

    RegistryIdentifier register(String actType, Optional<String> identifier, Optional<String> title,
                                 String publicationUrl, String registeredByAuthorityBodyCode, Actor actor);
}
