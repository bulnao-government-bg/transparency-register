package bg.bulnao.trbg.m11.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.domain.NomenclatureValue;

import java.time.LocalDate;
import java.util.List;

/**
 * Административно управление на номенклатурите (чл. 5, ал. 4 от Наредбата;
 * чл. 11, ал. 6 НОИИСРЕАУ) — само за системния {@code ADMINISTRATOR}, само
 * през back-office (виж {@code NomenclatureAdminController}). Различно от
 * {@link ReadNomenclature} (публично четене на активните към дата стойности,
 * ползвано от формите за вписване) — тук се вижда ПЪЛНАТА история
 * (вкл. деактивирани/бъдещи стойности) и се редактира.
 */
public interface ManageNomenclature {

    /** Всички стойности от даден вид, независимо от периода на валидност — за администраторския списък. */
    List<NomenclatureValue> listAll(NomenclatureType type);

    /**
     * Деактивиране (край на валидност) на съществуваща стойност — старите записи, позоваващи се
     * на нея, остават валидни (версиониране по чл. 11, ал. 6 НОИИСРЕАУ), но стойността спира да
     * се предлага при ново вписване от {@code validUntil} насетне.
     */
    NomenclatureValue deactivate(RegistryIdentifier id, LocalDate validUntil, Actor actor);

    /** Промяна на реда за показване (dropdown-и + администраторски списък) — витринна
     * метаданна, не версионирана факт, затова е директна редакция, не деактивиране+добавяне. */
    NomenclatureValue reorder(RegistryIdentifier id, int sortOrder, Actor actor);
}

