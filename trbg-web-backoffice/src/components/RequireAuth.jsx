import { Navigate, useLocation } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";

/**
 * @param {string[]} [roles] - ако е зададен, страницата изисква session.role
 *   да е сред тях (напр. само ADMINISTRATOR за управление на потребители).
 */
export default function RequireAuth({ children, roles }) {
  const { isAuthenticated, session, certChecked } = useAuth();
  const location = useLocation();

  // Изчакваме първата проверка на клиентския сертификат, за да не мигне /login.
  if (!certChecked) {
    return <p className="lead" style={{ padding: "2rem" }}>Проверка на достъпа…</p>;
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }
  if (roles && !roles.includes(session.role)) {
    return (
      <section>
        <h1>Нямате достъп</h1>
        <p className="lead">Тази страница е достъпна само за: {roles.join(", ")}.</p>
      </section>
    );
  }
  return children;
}
