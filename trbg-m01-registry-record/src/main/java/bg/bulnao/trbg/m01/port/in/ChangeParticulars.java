package bg.bulnao.trbg.m01.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.Particulars;
import bg.bulnao.trbg.m01.domain.Principal;

import java.util.List;
import java.util.Optional;

public interface ChangeParticulars {

    /**
     * @param newPrincipal   възложителят след промяната — трябва да е от същия вид (или отсъствие)
     *                       като досегашния, виж {@link bg.bulnao.trbg.m01.domain.RegistryRecord#changeParticulars}
     * @param policyAreas    новите кодове от номенклатура POLICYAREAS (М11) — 1..*
     * @param areaOfInterest новите кодове от номенклатура AREAOFINTEREST (М11) — 1..*
     * @param systemNote     {@code null} за потребителска "Промяна на обстоятелства"; иначе кратко описание
     *                       на служебната корекция (напр. синхронизация от М03) — журнализира се отделно
     *                       от потребителска промяна, за да не изглеждат едно и също нещо в М12.
     */
    void changeParticulars(RegistryIdentifier id, Particulars newParticulars, Optional<Principal> newPrincipal,
                            List<String> policyAreas, List<String> areaOfInterest, Actor actor, String systemNote);
}
