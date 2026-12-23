import { useEffect, useMemo, useRef, useState } from "react";
import FormError from "../components/FormError";
import { useLocation, useSearchParams } from "react-router-dom";
import { adminUsers } from "../api/adminUsers";
import { useAuthorityBodyName } from "../hooks/useAuthorityBodyName";
import NomenclatureSelect from "../components/NomenclatureSelect";
import MaskedIdentifier from "../components/MaskedIdentifier";
import ConfirmModal from "../components/ConfirmModal";
import ReasonModal from "../components/ReasonModal";
import { maskEgn } from "../utils/egnMask";
import { sortByDateDesc } from "../utils/dateFormat";

const ROLE_OPTIONS = [
  "INTEREST_REPRESENTATIVE",
  "INSTITUTION_ADMIN",
  "AUDIT_OFFICE_OFFICIAL",
  "ADMINISTRATOR",
];

const AUTHORITY_BODY_ROLES = new Set(["INSTITUTION_ADMIN", "CALENDAR_USER"]);

// "Всички потребители" расте неограничено с годините — клиентска пагинация вместо
// рендиране на целия списък наведнъж (виртуализация не си заслужава на този мащаб).
const PAGE_SIZE = 25;

/** Ролевите опции за редакция — винаги включват текущата роля на реда, дори ако е извън ROLE_OPTIONS (напр. CALENDAR_USER). */
function editRoleOptions(currentRole) {
  return ROLE_OPTIONS.includes(currentRole) ? ROLE_OPTIONS : [currentRole, ...ROLE_OPTIONS];
}

function matchesQuery(u, query, authorityBodyName) {
  const q = query.trim().toLowerCase();
  if (!q) return true;
  return [u.username, u.personIdentifier, u.fullName, u.role, authorityBodyName(u.authorityBodyCode)]
    .filter(Boolean)
    .some((f) => f.toLowerCase().includes(q));
}

function PendingTable({ items, onApprove, onReject, onDownloadDocument, busy, authorityBodyName }) {
  return (
    <>
      <h2>Чакащи одобрение — Администратори на институции по чл. 5</h2>
      <div className="card">
      <table className="results-table">
        <thead>
          <tr>
            <th>ЕГН/ЛНЧ</th>
            <th>Имена</th>
            <th>Институция</th>
            <th>Заявено на</th>
            <th>Действия</th>
          </tr>
        </thead>
        <tbody>
          {items.length === 0 && (
            <tr>
              <td colSpan={5}>Няма чакащи заявки.</td>
            </tr>
          )}
          {items.map((u) => (
            <tr key={u.id}>
              <td>
                <MaskedIdentifier value={u.username} />
              </td>
              <td>{u.fullName}</td>
              <td>{authorityBodyName(u.authorityBodyCode)}</td>
              <td>{new Date(u.createdAt).toLocaleString("bg-BG")}</td>
              <td className="row-actions">
                {u.hasAuthorizationDocument && (
                  <button type="button" disabled={busy} onClick={() => onDownloadDocument(u.id)}>
                    Изтегли заповедта
                  </button>
                )}
                <button type="button" disabled={busy} onClick={() => onApprove(u.id)}>
                  Одобри
                </button>
                <button type="button" disabled={busy} onClick={() => onReject(u.id)}>
                  Откажи
                </button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      </div>
    </>
  );
}

function EditRow({ user, onSave, onCancel, busy }) {
  const [form, setForm] = useState({
    fullName: user.fullName,
    role: user.role,
    authorityBodyCode: user.authorityBodyCode || "",
  });
  const needsAuthorityBody = AUTHORITY_BODY_ROLES.has(form.role);
  const fullNameRef = useRef(null);

  // Фокус в първото поле, щом редът влезе в режим редакция — иначе клавиатурен
  // потребител трябва да търси къде кацна фокусът след клика върху "Редакция".
  useEffect(() => {
    fullNameRef.current?.focus();
  }, []);

  const canSave = form.fullName.trim() && (!needsAuthorityBody || form.authorityBodyCode);

  return (
    <tr>
      <td>
        <MaskedIdentifier value={user.username} />
      </td>
      <td>
        <input
          ref={fullNameRef}
          value={form.fullName}
          onChange={(e) => setForm((f) => ({ ...f, fullName: e.target.value }))}
          aria-label="Пълно име"
          required
        />
      </td>
      <td>
        <select
          value={form.role}
          onChange={(e) => setForm((f) => ({ ...f, role: e.target.value }))}
          aria-label="Роля"
        >
          {editRoleOptions(user.role).map((r) => (
            <option key={r} value={r}>
              {r}
            </option>
          ))}
        </select>
      </td>
      <td>
        {needsAuthorityBody ? (
          <NomenclatureSelect
            type="AREAOFINTEREST"
            value={form.authorityBodyCode}
            onChange={(v) => setForm((f) => ({ ...f, authorityBodyCode: v }))}
            label="Институция"
            required
          />
        ) : (
          "—"
        )}
      </td>
      <td className="row-actions">
        <button
          type="button"
          disabled={busy || !canSave}
          onClick={() => onSave(user.id, form.fullName, form.role, needsAuthorityBody ? form.authorityBodyCode : null)}
        >
          Запази
        </button>
        <button type="button" disabled={busy} onClick={onCancel}>
          Отказ
        </button>
      </td>
    </tr>
  );
}

function AllUsersTable({ items, onActivate, onDeactivate, onSaveEdit, busy, authorityBodyName }) {
  const [editingId, setEditingId] = useState(null);

  return (
    <>
      <div className="card">
      <table className="results-table">
        <thead>
          <tr>
            <th>Потребител</th>
            <th>Имена</th>
            <th>Роля</th>
            <th>Институция</th>
            <th>Активен</th>
            <th>Действия</th>
          </tr>
        </thead>
        <tbody>
          {items.length === 0 && (
            <tr>
              <td colSpan={6}>Няма записи.</td>
            </tr>
          )}
          {items.map((u) =>
            editingId === u.id ? (
              <EditRow
                key={u.id}
                user={u}
                busy={busy}
                onCancel={() => setEditingId(null)}
                onSave={(id, fullName, role, authorityBodyCode) => {
                  onSaveEdit(id, fullName, role, authorityBodyCode);
                  setEditingId(null);
                }}
              />
            ) : (
              <tr key={u.id}>
                <td>
                  <MaskedIdentifier value={u.username} />
                </td>
                <td>{u.fullName}</td>
                <td>{u.role}</td>
                <td>{authorityBodyName(u.authorityBodyCode)}</td>
                <td>{u.active ? "Да" : "Не"}</td>
                <td className="row-actions">
                  <button type="button" disabled={busy} onClick={() => setEditingId(u.id)}>
                    Редакция
                  </button>
                  {u.active ? (
                    <button type="button" disabled={busy} onClick={() => onDeactivate(u.id)}>
                      Деактивирай
                    </button>
                  ) : (
                    u.registrationStatus === "ACTIVE" && (
                      <button type="button" disabled={busy} onClick={() => onActivate(u.id)}>
                        Активирай
                      </button>
                    )
                  )}
                </td>
              </tr>
            )
          )}
        </tbody>
      </table>
      </div>
    </>
  );
}

function ProvisionForm({ onSubmit, busy }) {
  const [form, setForm] = useState({
    role: "AUDIT_OFFICE_OFFICIAL",
    fullName: "",
    personIdentifier: "",
    authorityBodyCode: "",
  });
  const needsAuthorityBody = AUTHORITY_BODY_ROLES.has(form.role);

  function update(field) {
    return (e) => setForm((f) => ({ ...f, [field]: e.target.value }));
  }

  async function handleSubmit(e) {
    e.preventDefault();
    if (await onSubmit({ ...form, authorityBodyCode: needsAuthorityBody ? form.authorityBodyCode : null })) {
      setForm({ role: "AUDIT_OFFICE_OFFICIAL", fullName: "", personIdentifier: "", authorityBodyCode: "" });
    }
  }

  return (
    <>
      <h2>Служебно създаване на потребител</h2>
      <p className="lead">Входът е през ЕГН/ЛНЧ (електронен подпис), без парола.</p>
      <form onSubmit={handleSubmit} className="search-form">
        <input
          placeholder="ЕГН/ЛНЧ"
          aria-label="ЕГН/ЛНЧ"
          value={form.personIdentifier}
          onChange={(e) => setForm((f) => ({ ...f, personIdentifier: maskEgn(e.target.value) }))}
          inputMode="numeric"
          pattern="\d{10}"
          maxLength={10}
          spellCheck={false}
          required
        />
        <input
          placeholder="Пълно име"
          aria-label="Пълно име"
          value={form.fullName}
          onChange={update("fullName")}
          required
        />
        <select value={form.role} onChange={update("role")} aria-label="Роля">
          {ROLE_OPTIONS.map((r) => (
            <option key={r} value={r}>
              {r}
            </option>
          ))}
        </select>
        {needsAuthorityBody && (
          <NomenclatureSelect
            type="AREAOFINTEREST"
            value={form.authorityBodyCode}
            onChange={(v) => setForm((f) => ({ ...f, authorityBodyCode: v }))}
            label="Институция"
            placeholder="Изберете институция…"
            required
          />
        )}
        <button type="submit" disabled={busy}>
          Създай
        </button>
      </form>
    </>
  );
}

export default function UserManagementPage() {
  const authorityBodyName = useAuthorityBodyName();
  const [pending, setPending] = useState([]);
  const [all, setAll] = useState([]);
  // Да оцеляват презареждане/бутон "назад": страницата е в URL, а търсенето (може да е ЕГН) — само в
  // състоянието на историята.
  const [searchParams, setSearchParams] = useSearchParams();
  const location = useLocation();
  const query = location.state?.q || "";
  const page = Number(searchParams.get("page")) || 0;
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [approveTarget, setApproveTarget] = useState(null);
  const [rejectTarget, setRejectTarget] = useState(null);

  function setQuery(next) {
    setSearchParams(
      (prev) => {
        const p = new URLSearchParams(prev);
        p.delete("q");
        p.delete("page");
        return p;
      },
      { replace: true, state: { q: next } }
    );
  }
  function setPage(next) {
    setSearchParams(
      (prev) => {
        const p = new URLSearchParams(prev);
        if (next) p.set("page", String(next));
        else p.delete("page");
        return p;
      },
      { replace: true, state: location.state }
    );
  }

  function refresh() {
    setLoading(true);
    Promise.all([adminUsers.pending(), adminUsers.list()])
      .then(([p, a]) => {
        setPending(p);
        setAll(a);
      })
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }

  useEffect(refresh, []);

  const filteredAll = useMemo(
    () => sortByDateDesc(all.filter((u) => matchesQuery(u, query, authorityBodyName)), (u) => u.createdAt),
    [all, query, authorityBodyName]
  );
  const totalPages = Math.max(1, Math.ceil(filteredAll.length / PAGE_SIZE));
  const safePage = Math.min(page, totalPages - 1);
  const pagedAll = useMemo(
    () => filteredAll.slice(safePage * PAGE_SIZE, safePage * PAGE_SIZE + PAGE_SIZE),
    [filteredAll, safePage]
  );

  const sortedPending = useMemo(() => sortByDateDesc(pending, (u) => u.createdAt), [pending]);

  async function withBusy(action) {
    setBusy(true);
    setError(null);
    try {
      await action();
      refresh();
      return true;
    } catch (err) {
      setError(err.message);
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function downloadAuthorizationDocument(id) {
    setError(null);
    try {
      const response = await adminUsers.downloadAuthorizationDocument(id);
      const blob = await response.blob();
      const url = URL.createObjectURL(blob);
      window.open(url, "_blank", "noopener,noreferrer");
    } catch (err) {
      setError(err.message);
    }
  }

  return (
    <section>
      <h1>Управление на потребители</h1>
      <p className="lead">
        Одобрение на заявки за Администратор на институция по чл. 5 и служебно управление на всички потребители.
        Достъпно само за системния Администратор, само през back-office.
      </p>
      {error && (
        <FormError>
          {error}
        </FormError>
      )}
      {loading ? (
        <p>Зареждане…</p>
      ) : (
        <>
          <PendingTable
            items={sortedPending}
            busy={busy}
            onApprove={(id) => setApproveTarget(id)}
            onReject={(id) => setRejectTarget(id)}
            onDownloadDocument={downloadAuthorizationDocument}
            authorityBodyName={authorityBodyName}
          />
          <ConfirmModal
            open={approveTarget != null}
            title="Одобряване на заявка"
            message="Сигурни ли сте, че искате да одобрите тази заявка за Администратор на институция по чл. 5?"
            confirmLabel="Одобри"
            busy={busy}
            onCancel={() => setApproveTarget(null)}
            onConfirm={() => {
              const id = approveTarget;
              setApproveTarget(null);
              withBusy(() => adminUsers.approve(id));
            }}
          />
          <ReasonModal
            open={rejectTarget != null}
            title="Отказ на заявка"
            label="Сигурни ли сте, че искате да направите отказ? Моля, впишете мотивите за отказа:"
            placeholder="Мотиви за отказа…"
            confirmLabel="Откажи заявката"
            busy={busy}
            onCancel={() => setRejectTarget(null)}
            onConfirm={(reason) => {
              const id = rejectTarget;
              setRejectTarget(null);
              withBusy(() => adminUsers.reject(id, reason));
            }}
          />
          <ProvisionForm busy={busy} onSubmit={(form) => withBusy(() => adminUsers.provision(form))} />
          <h2>Всички потребители</h2>
          <div className="search-form">
            <div className="search-wrap">
              <span className="ic" aria-hidden="true">🔎</span>
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Търси по потребител, ЕГН/ЛНЧ, имена, роля или институция…"
                aria-label="Търсене на потребители"
              />
            </div>
          </div>
          <AllUsersTable
            items={pagedAll}
            busy={busy}
            onActivate={(id) => withBusy(() => adminUsers.activate(id))}
            onDeactivate={(id) => withBusy(() => adminUsers.deactivate(id))}
            onSaveEdit={(id, fullName, role, authorityBodyCode) =>
              withBusy(() => adminUsers.update(id, { fullName, role, authorityBodyCode }))
            }
            authorityBodyName={authorityBodyName}
          />
          <div className="row-actions">
            <button type="button" disabled={safePage === 0} onClick={() => setPage(safePage - 1)}>
              ← Предишна
            </button>
            <span>
              Страница {safePage + 1} от {totalPages} ({filteredAll.length} потребители)
            </span>
            <button type="button" disabled={safePage + 1 >= totalPages} onClick={() => setPage(safePage + 1)}>
              Следваща →
            </button>
          </div>
        </>
      )}
    </section>
  );
}
