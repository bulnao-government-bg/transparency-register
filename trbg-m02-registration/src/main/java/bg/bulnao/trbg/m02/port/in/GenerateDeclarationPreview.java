package bg.bulnao.trbg.m02.port.in;

import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.util.UUID;

/**
 * Генерира PDF предварителен преглед на декларацията по чл. 5, ал. 7 от Наредба № Н-1
 * (Приложението), попълнен с вече въведените в стъпка 1 данни на партидата, запечатан с
 * PAdES подпис на системата (виж {@code DeclarationPreviewService}); достъпен само докато вписването тече.
 * Достъпен за акаунта, подал стъпка 1, ИЛИ за потребител със самоличностно съвпадение — виж
 * {@code RegistryRecord#isAccessibleBy}.
 */
public interface GenerateDeclarationPreview {

    /** Декларация за конкретния подписващ ({@code signerIdentifier}) — един печат на (партида, подписващ). */
    byte[] generate(RegistryIdentifier id, UUID currentAccountId, String currentPersonIdentifier,
                    String signerIdentifier);
}
