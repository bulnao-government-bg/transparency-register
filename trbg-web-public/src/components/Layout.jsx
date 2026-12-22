import { useEffect, useRef, useState } from "react";
import { Link, NavLink, Outlet, useLocation, useNavigate } from "react-router-dom";
import { useAuth, ROLE_LABELS } from "../auth/AuthContext";
import Icon from "./Icon";
import { PageHeaderProvider, usePageHeaderContext } from "./PageHeaderContext";
import { useAuthorityBodyName } from "../hooks/useAuthorityBodyName";
import { useUnreadMessages } from "../hooks/useUnreadMessages";

const CAN_SELF_REGISTER = new Set(["INTEREST_REPRESENTATIVE", "LEGAL_REPRESENTATIVE", "AUTHORIZED_PERSON"]);
const AUTHORITY_BODY_ROLES = new Set(["CALENDAR_USER"]);

/** Ролево-специфична навигация за служебната зона (/account/**) — sidebar вместо плосък
 * хоризонтален nav, за визуален паритет с back-office-а (виж App.css коментара за
 * .app-shell-service). Всяка роля вижда само екраните, до които реално има достъп. */
function navItemsFor(role) {
  if (CAN_SELF_REGISTER.has(role)) {
    return [
      { to: "/account", label: "Начало", icon: "🏠", end: true },
      { to: "/account/registrations", label: "Моите регистрации", icon: "📇" },
      { to: "/account/meetings", label: "Срещи", icon: "🗓️" },
      { to: "/account/inbox", label: "Съобщения", icon: "✉️" },
    ];
  }
  if (AUTHORITY_BODY_ROLES.has(role)) {
    return [
      { to: "/account", label: "Начало", icon: "🏠", end: true },
      { to: "/account/meetings", label: "Календар за срещи", icon: "🗓️" },
      { to: "/account/draft-acts", label: "Проекти на актове", icon: "📄" },
    ];
  }
  if (role === "INSTITUTION_ADMIN") {
    return [
      { to: "/account", label: "Начало", icon: "🏠", end: true },
      { to: "/account/meetings", label: "Календар за срещи", icon: "🗓️" },
      { to: "/account/draft-acts", label: "Проекти на актове", icon: "📄" },
      { to: "/account/institution-representatives", label: "Представители по моята институция", icon: "📇" },
      { to: "/account/institution-users", label: "Потребители на институцията", icon: "👥" },
      { to: "/account/partner-client", label: "Партньорски достъп (API)", icon: "🔌" },
    ];
  }
  return [{ to: "/account", label: "Начало", icon: "🏠", end: true }];
}

const INFO_LINKS = [
  { to: "/legislation", label: "Нормативна уредба" },
  { to: "/reports", label: "Доклади и публикации" },
  { to: "/faq", label: "Често задавани въпроси" },
  { to: "/guidelines", label: "Указания" },
];

/** Постоянна публична навигация — услугите (справка/календар/отворени данни) са достъпни
 * от всяка страница, не само през картите на началния екран. „Информация" е падащо меню
 * към статичните страници. Логото е връзката към началото. */
function PublicNav() {
  const location = useLocation();
  const { isAuthenticated } = useAuth();
  const [menuOpen, setMenuOpen] = useState(false);
  const [infoOpen, setInfoOpen] = useState(false);
  const infoRef = useRef(null);

  // Затваря менюто/падащото при навигация към нова страница.
  useEffect(() => {
    setMenuOpen(false);
    setInfoOpen(false);
  }, [location.pathname]);

  // Затваря падащото „Информация" при клик извън него.
  useEffect(() => {
    if (!infoOpen) return;
    function onDocClick(e) {
      if (infoRef.current && !infoRef.current.contains(e.target)) setInfoOpen(false);
    }
    document.addEventListener("mousedown", onDocClick);
    return () => document.removeEventListener("mousedown", onDocClick);
  }, [infoOpen]);

  const linkClass = ({ isActive }) => "public-nav-link" + (isActive ? " active" : "");

  return (
    <nav className="public-nav" aria-label="Основна навигация">
      <button
        type="button"
        className="public-nav-toggle"
        aria-expanded={menuOpen}
        aria-controls="public-nav-list"
        onClick={() => setMenuOpen((v) => !v)}
      >
        <span aria-hidden="true">☰</span> Меню
      </button>
      <div id="public-nav-list" className={"public-nav-list" + (menuOpen ? " open" : "")}>
        <NavLink to="/search" className={linkClass}>
          <Icon name="search" size={16} />
          Справка в регистъра
        </NavLink>
        <NavLink to="/calendar" className={linkClass}>
          <Icon name="calendar" size={16} />
          Календар за срещи
        </NavLink>
        <NavLink to="/open-data" className={linkClass}>
          <Icon name="doc" size={16} />
          Отворени данни
        </NavLink>
        <div className={"public-nav-info" + (infoOpen ? " open" : "")} ref={infoRef}>
          <button
            type="button"
            className="public-nav-link"
            aria-expanded={infoOpen}
            onClick={() => setInfoOpen((v) => !v)}
          >
            Информация <span aria-hidden="true">▾</span>
          </button>
          <div className="public-nav-dropdown">
            {INFO_LINKS.map((l) => (
              <NavLink key={l.to} to={l.to} className={linkClass}>
                {l.label}
              </NavLink>
            ))}
          </div>
        </div>
        <Link to={isAuthenticated ? "/account" : "/login"} className="header-login">
          {isAuthenticated ? "Моят профил" : "Вход"}
        </Link>
      </div>
    </nav>
  );
}

export default function Layout() {
  const { isAuthenticated, session, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const unreadMessages = useUnreadMessages(isAuthenticated && CAN_SELF_REGISTER.has(session?.role));
  const [navOpen, setNavOpen] = useState(false);

  useEffect(() => setNavOpen(false), [location.pathname]);

  function handleLogout() {
    logout();
    navigate("/");
  }

  // Sidebar-ът (служебна зона) е само за /account/** — публичните страници (справка,
  // календар, отворени данни, инфо) винаги ползват простия хоризонтален header, дори
  // за логнат потребител. Иначе „Справка в регистъра" се отваряше в служебния shell.
  const inAccountArea = location.pathname.startsWith("/account");

  if (!isAuthenticated || !inAccountArea) {
    return (
      <div className="app-shell">
        <header className="app-header">
          <a href="#main-content" className="skip-link">
            Към съдържанието
          </a>
          <Link to="/" className="brand">
            <img src="/logo_cropBG.jpg" alt="Сметна палата на Република България" className="brand-eagle" />
            <span className="brand-word">Регистър за прозрачност</span>
          </Link>
          <PublicNav />
        </header>
        <main className="app-main" id="main-content" tabIndex={-1}>
          <Outlet />
        </main>
        <footer className="site-footer">
          <div className="site-footer-inner">
            <div className="site-footer-brand">
              <img
                src="/logo_cropBG.jpg"
                alt="Сметна палата на Република България"
                className="site-footer-logo"
              />
              <div>
                <div className="site-footer-name">Регистър за прозрачност</div>
                <div className="site-footer-copy">© 2026 Сметна палата на Република България</div>
              </div>
            </div>

            <nav className="site-footer-col" aria-label="Нормативна база">
              <div className="site-footer-heading">Нормативна база</div>
              <Link to="/legislation">Нормативна уредба</Link>
              <Link to="/reports">Доклади и публикации</Link>
              <Link to="/faq">Често задавани въпроси</Link>
              <Link to="/guidelines">Указания</Link>
            </nav>

            <nav className="site-footer-col" aria-label="Политики">
              <div className="site-footer-heading">Политики</div>
              <Link to="/accessibility-policy">Политика за достъпност</Link>
              <Link to="/cookies">Политика за бисквитки</Link>
            </nav>

            <div className="site-footer-contacts">
              <div className="site-footer-heading">Контакти</div>
              <address>
                София 1000, ул. „Екзарх Йосиф“ № 37
                <br />
                <a href="tel:+35929810698">+359 2 981 06 98</a>
                <br />
                <a href="mailto:delovodstvo@bulnao.government.bg">delovodstvo@bulnao.government.bg</a>
              </address>
            </div>
          </div>
        </footer>
      </div>
    );
  }

  const navItems = navItemsFor(session.role);
  const displayName = session.fullName || session.username || "";
  const initials = displayName.trim().slice(0, 1).toUpperCase() || "?";

  return (
    <PageHeaderProvider>
      <div className="app-shell-service">
        <aside className="sidebar">
          <a href="#main-content" className="skip-link">
            Към съдържанието
          </a>
          <Link to="/account" className="brand">
            <img src="/logo_cropBG.jpg" alt="Сметна палата на Република България" className="brand-logo" />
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
              const badge = item.to === "/account/inbox" && unreadMessages > 0 ? unreadMessages : 0;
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
          <div className="sidebar-foot">Информационна система на Сметната палата по ЗППИ и Наредба № Н-1</div>
        </aside>
        <div className="main-col">
          <TopBar
            displayName={displayName}
            initials={initials}
            role={session.role}
            authorityBodyCode={session.authorityBodyCode}
            onLogout={handleLogout}
          />
          <main className="app-main" id="main-content" tabIndex={-1}>
            <Outlet />
          </main>
        </div>
      </div>
    </PageHeaderProvider>
  );
}

/** Заглавие+подзаглавие на текущата страница (зададени през usePageHeader) + аватар/изход —
 * всичко на един ред, matching прототипа (виж PageHeaderContext.jsx). */
function TopBar({ displayName, initials, role, authorityBodyCode, onLogout }) {
  const { header } = usePageHeaderContext();
  const authorityBodyName = useAuthorityBodyName();
  return (
    <header className="topbar">
      <div className="topbar-title">
        <h1>{header.title}</h1>
        {header.subtitle && (
          <p className="topbar-subtitle" title={header.subtitle}>
            {header.subtitle}
          </p>
        )}
      </div>
      <div className="topbar-actions">
        <div className="who">
          <div className="av">{initials}</div>
          <div>
            <div className="who-name">{displayName}</div>
            <div className="who-role">{ROLE_LABELS[role] || role}</div>
            {authorityBodyCode && <div className="who-institution">{authorityBodyName(authorityBodyCode)}</div>}
          </div>
        </div>
        <button type="button" className="icon-button-link" title="Изход" aria-label="Изход" onClick={onLogout}>
          <span aria-hidden="true">🚪</span>
        </button>
      </div>
    </header>
  );
}
