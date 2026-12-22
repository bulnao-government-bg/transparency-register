import { useEffect, useState } from "react";
import { Link, NavLink, Outlet, useLocation, useNavigate } from "react-router-dom";
import { useAuth, ROLE_LABELS } from "../auth/AuthContext";
import { useUnreadMessages } from "../hooks/useUnreadMessages";

/** Ролево-специфична sidebar навигация — виж огледалния коментар в
 * trbg-web-public/src/components/Layout.jsx. AUDIT_OFFICE_OFFICIAL няма достъп до
 * "Потребители"/"Номенклатури" (само системният ADMINISTRATOR). */
function navItemsFor(role) {
  const base = [
    { to: "/", label: "Начало", icon: "🏠", end: true },
    { to: "/review-queue", label: "Работен списък", icon: "📋" },
    { to: "/notifications", label: "Съобщения", icon: "📥" },
    { to: "/reporting", label: "Отчетност", icon: "📊" },
  ];
  if (role === "ADMINISTRATOR") {
    base.push(
      { to: "/users", label: "Потребители", icon: "👥" },
      { to: "/nomenclatures", label: "Номенклатури", icon: "🏷️" },
      { to: "/content-pages", label: "Информационни страници", icon: "📄" },
      { to: "/notification-templates", label: "Шаблони за съобщения", icon: "✉️" },
      { to: "/outgoing-emails", label: "Изходящи е-писма", icon: "📤" },
      { to: "/draft-act-links", label: "Проекти на актове", icon: "🔗" },
      { to: "/reconciliation", label: "Равнение с външни регистри", icon: "🔄" },
      // Одитен журнал: скрит от менюто, маршрутът /journal остава (само ADMINISTRATOR).
      { to: "/partner-clients", label: "Партньорски API клиенти", icon: "🔑" }
    );
  }
  return base;
}

export default function Layout() {
  const { session, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const unreadMessages = useUnreadMessages();
  const [navOpen, setNavOpen] = useState(false);

  useEffect(() => setNavOpen(false), [location.pathname]);

  function handleLogout() {
    logout();
    navigate("/login");
  }

  const navItems = navItemsFor(session.role);
  const displayName = session.fullName || session.username || "";
  const initials = displayName.trim().slice(0, 1).toUpperCase() || "?";

  return (
    <div className="app-shell-service">
      <a href="#main-content" className="skip-link">
        Към съдържанието
      </a>
      <aside className="sidebar">
        <Link to="/" className="brand">
          <span>Регистър за прозрачност</span>
        </Link>
        <button
          type="button"
          className="sidebar-toggle"
          aria-expanded={navOpen}
          aria-controls="side-nav-list"
          onClick={() => setNavOpen((v) => !v)}
        >
          <span aria-hidden="true">☰</span> Меню
        </button>
        <nav className={"side-nav" + (navOpen ? " open" : "")} id="side-nav-list">
          {navItems.map((item) => {
            const badge = item.to === "/notifications" && unreadMessages > 0 ? unreadMessages : 0;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                className={({ isActive }) => "side-nav-item" + (isActive ? " active" : "")}
                aria-label={badge > 0 ? `${item.label} — ${badge} непрочетени съобщения` : undefined}
              >
                <span className="ic" aria-hidden="true">{item.icon}</span> {item.label}
                {badge > 0 && (
                  <span className="side-nav-badge" aria-hidden="true">{badge > 99 ? "99+" : badge}</span>
                )}
              </NavLink>
            );
          })}
        </nav>
        <div className="sidebar-foot">Back-office на Сметната палата</div>
      </aside>
      <div className="main-col">
        <header className="topbar">
          <div className="who">
            <div className="av">{initials}</div>
            <div>
              <div className="who-name">{displayName}</div>
              <div className="who-role">{ROLE_LABELS[session.role] || session.role}</div>
            </div>
          </div>
          <button type="button" className="icon-button-link" title="Изход" aria-label="Изход" onClick={handleLogout}>
            <span aria-hidden="true">🚪</span>
          </button>
        </header>
        <main className="app-main" id="main-content" tabIndex={-1}>
          <Outlet />
        </main>
      </div>
    </div>
  );
}
