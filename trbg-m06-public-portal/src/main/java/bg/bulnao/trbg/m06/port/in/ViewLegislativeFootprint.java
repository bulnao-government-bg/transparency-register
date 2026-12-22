package bg.bulnao.trbg.m06.port.in;

import bg.bulnao.trbg.m06.domain.PublicDraftActFootprint;

import java.util.Optional;

/** Публична визуализация на законодателния отпечатък (чл. 9 ЗППИ; чл. 11 от Наредбата). */
public interface ViewLegislativeFootprint {

    Optional<PublicDraftActFootprint> footprint(String draftActId);
}
