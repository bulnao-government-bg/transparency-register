package bg.bulnao.trbg.m11.port.out;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.domain.NomenclatureValue;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface NomenclatureRepository {

    void save(NomenclatureValue value);

    List<NomenclatureValue> findByType(NomenclatureType type, LocalDate activeOn);

    /** Всички стойности от даден вид, независимо от периода на валидност — за администраторския списък. */
    List<NomenclatureValue> findAllByType(NomenclatureType type);

    Optional<NomenclatureValue> findById(RegistryIdentifier id);
}

