package bg.bulnao.trbg.m06.domain;

import java.util.List;
import java.util.Optional;

/** Публичен законодателен отпечатък (чл. 9 ЗППИ; чл. 11 от Наредбата) — проект + верига срещи. */
public record PublicDraftActFootprint(String draftActId, String actType, Optional<String> identifier,
                                       String publicationUrl, List<PublicMeeting> meetings) {
}
