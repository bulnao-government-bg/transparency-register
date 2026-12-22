import { Navigate, useLocation } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";

/**
 * @param {string[]} [roles] - ако е зададен, страницата изисква session.role
 *   да е сред тях (напр. само INSTITUTION_ADMIN за управление на институционални потребители).
 */
export default function RequireAuth({ children, roles }) {
  const { isAuthenticated, session } = useAuth();
  const location = useLocation();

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
