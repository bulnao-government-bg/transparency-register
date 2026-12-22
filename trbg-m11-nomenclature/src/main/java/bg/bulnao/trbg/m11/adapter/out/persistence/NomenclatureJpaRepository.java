package bg.bulnao.trbg.m11.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface NomenclatureJpaRepository extends JpaRepository<NomenclatureValueEntity, UUID> {

    List<NomenclatureValueEntity> findByType(String type);
}
