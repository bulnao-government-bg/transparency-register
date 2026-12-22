package bg.bulnao.trbg.m11.port.in;

import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.domain.NomenclatureValue;

import java.time.LocalDate;
import java.util.List;

public interface ReadNomenclature {

    /** Активните стойности от даден вид номенклатура към конкретна дата. */
    List<NomenclatureValue> activeOn(NomenclatureType type, LocalDate date);
}
