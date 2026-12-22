package bg.bulnao.trbg.m05.domain;

import bg.bulnao.trbg.m04.domain.MeetingNumber;

import java.time.Instant;

/**
 * Връзка проект на акт ↔ среща с момента на свързване ({@code draft_act_meeting_link.linked_at},
 * V29). {@code linkedAt} е {@code null} за редове, мигрирани от старата схема — тогава
 * 3-дневният прозорец за разкачане не важи (виж {@code DraftActService#unlink}).
 */
public record MeetingLink(MeetingNumber meetingNumber, Instant linkedAt) {
}
