package bg.bulnao.trbg.m06.domain;

/**
 * Публична проекция на деклариран от представителя проект на акт по чл. 3, ал. 1
 * ЗППИ (обстоятелство по чл. 14 — публично). Огледало на
 * {@code m01.domain.DraftActReference}, но само публичните полета. {@code actType}
 * е код от номенклатура ACTTYPE (М11) — фронтендът го разрешава до име. {@code declaredAt} —
 * моментът на деклариране; {@code null} за записи отпреди въвеждането на полето.
 */
public record PublicDraftAct(String actType, String actId, String actLink, String description,
                             java.time.Instant declaredAt) {
}
