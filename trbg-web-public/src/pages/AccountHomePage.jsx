import { Link } from "react-router-dom";
import { useAuth, ROLE_LABELS } from "../auth/AuthContext";
import { useAuthorityBodyName } from "../hooks/useAuthorityBodyName";
import { usePageHeader } from "../components/PageHeaderContext";

const CAN_SELF_REGISTER = new Set(["INTEREST_REPRESENTATIVE", "LEGAL_REPRESENTATIVE", "AUTHORIZED_PERSON"]);
// Институционалната страна по чл. 5 — и двете роли протоколират срещи (виж
// SecurityConfig.MEETING_WRITE_ROLES), не само CALENDAR_USER.
const AUTHORITY_BODY_ROLES = new Set(["CALENDAR_USER", "INSTITUTION_ADMIN"]);
const CAN_LINK_DRAFT_ACTS = new Set(["CALENDAR_USER", "INSTITUTION_ADMIN"]);

export default function AccountHomePage() {
  const { session } = useAuth();
  const authorityBodyName = useAuthorityBodyName();
  const isAuthorityBody = AUTHORITY_BODY_ROLES.has(session.role);
  usePageHeader(
    "Начало",
    `Здравейте, ${session.fullName || session.username} (${ROLE_LABELS[session.role] || session.role})`
  );

  return (
    <section>
      <div className="action-grid">
        {CAN_SELF_REGISTER.has(session.role) && (
          <>
            <Link to="/account/registrations" className="action-card">
              <h2>
                <span className="ic">📇</span> Моите регистрации
              </h2>
              <p>Преглед на вписаните партиди и техния статус.</p>
            </Link>
            <Link to="/account/register" className="action-card">
              <h2>
                <span className="ic">📝</span> Нова регистрация
              </h2>
              <p>Подайте декларация за вписване като представител на интереси (чл. 13-14 ЗППИ).</p>
            </Link>
            <Link to="/account/registrations" className="action-card">
              <h2>
                <span className="ic">✏️</span> Промяна на обстоятелства
              </h2>
              <p>Подайте данни за настъпила промяна по вече вписана партида (чл. 5, ал. 8 от Наредбата № Н-1/08.07.2026 г.).</p>
            </Link>
            <Link to="/account/registrations" className="action-card">
              <h2>
                <span className="ic">📄</span> Проекти на актове
              </h2>
              <p>Подайте данни за нови проекти на актове по чл. 3, ал. 1 ЗППИ по вече вписана партида.</p>
            </Link>
          </>
        )}
        <Link to="/account/meetings" className="action-card">
          <h2>
            <span className="ic">🗓️</span> Срещи
          </h2>
          <p>
            {isAuthorityBody
              ? `Отразяване на проведените лични срещи от името на ${authorityBodyName(session.authorityBodyCode)}.`
              : "Преглед на срещи с Ваше участие (протоколирани от органа по чл. 5)."}
          </p>
        </Link>
        {CAN_LINK_DRAFT_ACTS.has(session.role) && (
          <Link to="/account/draft-acts" className="action-card">
            <h2>
              <span className="ic">🔗</span> Проекти на актове
            </h2>
            <p>Обвързване на срещи с публикувани проекти на актове по чл. 11 от Наредбата.</p>
          </Link>
        )}
        {session.role === "INSTITUTION_ADMIN" && (
          <Link to="/account/institution-users" className="action-card">
            <h2>
              <span className="ic">👥</span> Потребители на моята институция
            </h2>
            <p>Създавайте и управлявайте потребители за служители на Вашия орган по чл. 5 (календар).</p>
          </Link>
        )}
      </div>
    </section>
  );
}
