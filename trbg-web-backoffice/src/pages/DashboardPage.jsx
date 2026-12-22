import { Link } from "react-router-dom";
import { useAuth, ROLE_LABELS } from "../auth/AuthContext";

const COMMON_TILES = [
  {
    to: "/review-queue",
    icon: "📋",
    title: "Работен списък",
    text: "Партиди за проверка и за отстраняване на нередовности (чл. 3, чл. 7-8 от Наредбата).",
  },
  {
    to: "/reporting",
    icon: "📊",
    title: "Отчетност",
    text: "Статистика, срокове и контролни справки (чл. 19, ал. 2 ЗППИ).",
  },
];

/** Само за ADMINISTRATOR — същите маршрути като в менюто (Layout.jsx), защитени и в App.jsx/SecurityConfig. */
const ADMIN_TILES = [
  {
    to: "/users",
    icon: "👥",
    title: "Управление на потребители",
    text: "Заявки за администратор на институция за одобрение, роли и достъп на потребителите.",
  },
  {
    to: "/content-pages",
    icon: "📄",
    title: "Информационни страници",
    text: "Текстовете и прикачените файлове на публичния портал — политики, нормативна уредба, указания.",
  },
  {
    to: "/draft-act-links",
    icon: "🔗",
    title: "Проекти на актове",
    text: "Проектите на нормативни актове и обвързването им със срещи (чл. 11 от Наредбата).",
  },
  {
    to: "/reconciliation",
    icon: "🔄",
    title: "Равнение с външни регистри",
    text: "Сверка на партидите с ГРАО, Търговския регистър и БУЛСТАТ, преглед и прилагане на промените.",
  },
];

export default function DashboardPage() {
  const { session } = useAuth();
  const tiles = session.role === "ADMINISTRATOR" ? [...COMMON_TILES, ...ADMIN_TILES] : COMMON_TILES;

  return (
    <section>
      <h1>Начало</h1>
      <p className="lead">
        Здравейте, <strong>{session.fullName || session.username}</strong> ({ROLE_LABELS[session.role] || session.role}).
      </p>
      <div className="action-grid">
        {tiles.map((tile) => (
          <Link key={tile.to} to={tile.to} className="action-card">
            <h2>
              <span className="ic" aria-hidden="true">
                {tile.icon}
              </span>{" "}
              {tile.title}
            </h2>
            <p>{tile.text}</p>
          </Link>
        ))}
      </div>
    </section>
  );
}
