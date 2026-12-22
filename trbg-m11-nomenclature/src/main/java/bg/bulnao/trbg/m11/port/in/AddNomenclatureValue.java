package bg.bulnao.trbg.m11.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.domain.NomenclatureValue;

import java.time.LocalDate;

public interface AddNomenclatureValue {

    NomenclatureValue add(NomenclatureType type, String code, String name,
                           LocalDate validFrom, Actor actor);
}
