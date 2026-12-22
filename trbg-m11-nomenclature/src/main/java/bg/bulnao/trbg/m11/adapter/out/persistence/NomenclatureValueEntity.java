package bg.bulnao.trbg.m11.adapter.out.persistence;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "nomenclature_value")
public class NomenclatureValueEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "type", nullable = false, updatable = false, length = 64)
    private String type;

    @Column(name = "code", nullable = false, updatable = false, length = 64)
    private String code;

    @Column(name = "name", nullable = false, length = 512)
    private String name;

    @Column(name = "valid_from", nullable = false, updatable = false)
    private LocalDate validFrom;

    @Column(name = "valid_until")
    private LocalDate validUntil;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected NomenclatureValueEntity() {
    }

    public NomenclatureValueEntity(UUID id, String type, String code, String name,
                                    LocalDate validFrom, LocalDate validUntil, int sortOrder) {
        this.id = id;
        this.type = type;
        this.code = code;
        this.name = name;
        this.validFrom = validFrom;
        this.validUntil = validUntil;
        this.sortOrder = sortOrder;
    }

    public UUID getId() { return id; }
    public String getType() { return type; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public LocalDate getValidFrom() { return validFrom; }
    public LocalDate getValidUntil() { return validUntil; }
    public int getSortOrder() { return sortOrder; }
}
