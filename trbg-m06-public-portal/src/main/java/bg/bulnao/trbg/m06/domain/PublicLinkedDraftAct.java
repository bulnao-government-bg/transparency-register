package bg.bulnao.trbg.m06.domain;

import java.time.Instant;

/**
 * Публичен изглед на проект на акт, обвързан с дадена среща по чл. 11 от Наредбата
 * (връзката се пази в {@code draft_act_meeting_link}, М05). {@code actType} е код от
 * номенклатура ACTTYPE; фронтендът го разрешава до име. {@code linkedAt} е моментът на
 * обвързване (може да е {@code null} за стари редове без записана дата).
 */
public record PublicLinkedDraftAct(String actType, String identifier, String title,
                                    String publicationUrl, Instant linkedAt) {
}
