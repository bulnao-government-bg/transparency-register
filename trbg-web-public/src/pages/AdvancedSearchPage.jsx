import { useEffect, useMemo, useState } from "react";
import FormError from "../components/FormError";
import { useLocation, useNavigate, useSearchParams } from "react-router-dom";
import { publicPortal } from "../api/publicPortal";
import Icon from "../components/Icon";
import StatusBadge from "../components/StatusBadge";
import NomenclatureCombobox from "../components/NomenclatureCombobox";
import Pagination from "../components/Pagination";
import { useNomenclatureName } from "../hooks/useNomenclatureName";

const ENTRY_TYPE_LABELS = {
  NATURAL_PERSON: "Физическо лице",
  LEGAL_ENTITY: "Юридическо лице",
};

const STATUS_LABELS = {
  REGISTERED: "Вписан",
  DEREGISTERED: "Заличен",
};

const PAGE_SIZE = 20;

const EMPTY = {
  text: "",
  entryType: "",
  status: "",
  policyAreaCode: "",
  areaOfInterestCode: "",
  nationalId: "",
  registrationCode: "",
  registrationNumber: "",
};

const SORTERS = {
  name: (a, b) => (a.name || "").localeCompare(b.name || "", "bg"),
  registrationNumber: (a, b) => (a.registrationNumber || "").localeCompare(b.registrationNumber || ""),
  status: (a, b) => (a.status || "").localeCompare(b.status || "", "bg"),
};

/**
 * Справка в регистъра (`/search`) — разширено търсене по чл. 18, ал. 1 ЗППИ.
 * Всички попълнени полета се комбинират с И. Свободният текст обхваща
 * име/наименование, имена на представители и наименования на декларирани
 * проекти на актове. Резултатите се страницират от бекенда (PagedResult);
 * подредбата е клиентска и важи за текущата страница. Критериите, страницата и
 * подредбата са в адреса — „Назад" от партидата и споделеният линк връщат резултатите.
 * Изключение е ЕГН/ЛНЧ: пази се само в състоянието на историята, не в адреса.
 */
export default function AdvancedSearchPage() {
  const [params, setParams] = useSearchParams();
  const location = useLocation();
  const criterion = (k) => (k === "nationalId" ? location.state?.nationalId : params.get(k)) || "";
  // Ключ само по критериите — смяна на подредбата не тегли резултатите наново.
  const criteriaKey = JSON.stringify(Object.keys(EMPTY).map(criterion));
  const criteria = useMemo(() => {
    const c = Object.fromEntries(Object.keys(EMPTY).map((k) => [k, criterion(k)]));
    return Object.values(c).some((v) => v.trim() !== "") ? c : null;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [criteriaKey]);
  const page = Math.max(0, Number(params.get("page")) || 0);
  const sort = SORTERS[params.get("sort")] ? params.get("sort") : "name";
  const [form, setForm] = useState(() => criteria || EMPTY);
  const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const policyAreaName = useNomenclatureName("POLICYAREAS");
  const areaOfInterestName = useNomenclatureName("AREAOFINTEREST");
  const navigate = useNavigate();

  function set(field, value) {
    setForm((f) => ({ ...f, [field]: value }));
  }

  const hasCriteria = Object.values(form).some((v) => String(v).trim() !== "");

  useEffect(() => {
    setForm(criteria || EMPTY);
    if (criteria) runSearch(criteria, page);
    else setResult(null);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [criteria, page]);

  /** Записва критериите в адреса (нов запис в историята); търсенето тръгва от ефекта. */
  function pushParams(crit, pg) {
    const next = new URLSearchParams();
    const { nationalId, ...inUrl } = crit;
    Object.entries(inUrl).forEach(([k, v]) => String(v).trim() && next.set(k, String(v).trim()));
    if (pg) next.set("page", String(pg));
    if (sort !== "name") next.set("sort", sort);
    setParams(next, { state: nationalId.trim() ? { nationalId: nationalId.trim() } : null });
  }

  function changeSort(value) {
    const next = new URLSearchParams(params);
    if (value === "name") next.delete("sort");
    else next.set("sort", value);
    setParams(next, { replace: true, state: location.state });
  }

  async function runSearch(crit, pg) {
    setLoading(true);
    setError(null);
    try {
      const data = await publicPortal.search({ ...crit, page: pg, size: PAGE_SIZE });
      // ponytail: приемаме и стария формат (масив), ако бекендът още не е с PagedResult.
      const content = Array.isArray(data) ? data : Array.isArray(data?.content) ? data.content : [];
      const paged = {
        content,
        totalElements: Number.isFinite(data?.totalElements) ? data.totalElements : content.length,
        page: Number.isFinite(data?.page) ? data.page : pg,
        size: Number.isFinite(data?.size) && data.size > 0 ? data.size : PAGE_SIZE,
      };
      setResult(paged);
    } catch (err) {
      setError(err.message);
      setResult(null);
    } finally {
      setLoading(false);
    }
  }

  function handleSubmit(e) {
    e.preventDefault();
    if (!hasCriteria) {
      setError("Попълнете поне един критерий за търсене.");
      setResult(null);
      return;
    }
    // Същите критерии не задействат ефекта — напр. нов опит след грешка.
    const unchanged = criteria && page === 0 && Object.keys(EMPTY).every((k) => form[k].trim() === criteria[k].trim());
    if (unchanged) runSearch(criteria, 0);
    else pushParams(form, 0);
  }

  function handleReset() {
    setForm(EMPTY);
    setResult(null);
    setError(null);
    setParams({});
  }

  function goToPage(pg) {
    if (criteria) pushParams(criteria, pg);
  }

  const rows = useMemo(() => {
    if (!result) return [];
    return [...result.content].sort(SORTERS[sort] || SORTERS.name);
  }, [result, sort]);

  const total = result?.totalElements ?? 0;
  const pageCount = result ? Math.ceil(total / (result.size || PAGE_SIZE)) : 0;

  return (
    <section>
      <h1>Справка в регистъра</h1>
      <p className="lead">Разширено търсене на вписани представители на интереси.</p>

      <form className="panel stacked-form" onSubmit={handleSubmit}>
        <div className="search-field">
          <label htmlFor="search-text">Свободен текст</label>
          <input
            id="search-text"
            type="text"
            placeholder="Име на ФЛ, наименование и правна форма на ЮЛ, наименование/номер на проект на акт"
            value={form.text}
            onChange={(e) => set("text", e.target.value)}
          />
          <Icon name="search" size={18} />
        </div>

        <fieldset>
          <legend>Допълнителни критерии</legend>
          <div className="field-grid">
            <label>
              Вид на лицето
              <select value={form.entryType} onChange={(e) => set("entryType", e.target.value)}>
                <option value="">Всички</option>
                <option value="NATURAL_PERSON">Физическо лице</option>
                <option value="LEGAL_ENTITY">Юридическо лице</option>
              </select>
            </label>
            <label>
              Статус
              <select value={form.status} onChange={(e) => set("status", e.target.value)}>
                {/* Без избор сървърът връща само вписаните (docs/deregistration.md); изричното „Вписани" е критерий само по себе си. */}
                <option value="">—</option>
                <option value="REGISTERED">Вписани</option>
                <option value="DEREGISTERED">Заличени</option>
              </select>
            </label>
            <label>
              Сфера на дейност
              <NomenclatureCombobox
                type="POLICYAREAS"
                value={form.policyAreaCode}
                onChange={(v) => set("policyAreaCode", v)}
                placeholder="Всички"
              />
            </label>
            <label>
              Област на интерес
              <NomenclatureCombobox
                type="AREAOFINTEREST"
                value={form.areaOfInterestCode}
                onChange={(v) => set("areaOfInterestCode", v)}
                placeholder="Всички"
              />
            </label>
            <label>
              ЕГН/ЛНЧ
              <input
                type="text"
                inputMode="numeric"
                value={form.nationalId}
                onChange={(e) => set("nationalId", e.target.value)}
              />
            </label>
            <label>
              ЕИК
              <input
                type="text"
                value={form.registrationCode}
                onChange={(e) => set("registrationCode", e.target.value)}
              />
            </label>
            <label>
              Регистрационен номер от регистъра
              <input
                type="text"
                value={form.registrationNumber}
                onChange={(e) => set("registrationNumber", e.target.value)}
              />
            </label>
          </div>
        </fieldset>

        <div className="row-actions">
          <button type="submit" disabled={loading}>
            <Icon name="search" size={16} />
            {loading ? "Търсене…" : "Търси"}
          </button>
          <button type="button" className="link-button" onClick={handleReset}>
            Изчисти
          </button>
        </div>
      </form>

      {error && (
        <FormError>
          {error}
        </FormError>
      )}

      {result && !loading && (
        <>
          <div className="results-head">
            <span className="results-count" aria-live="polite">
              {total === 0 ? "Няма намерени резултати" : <>Намерени резултати: <b>{total}</b></>}
            </span>
            {total > 0 && (
              <label className="sort-select">
                Подреди по:
                <select value={sort} onChange={(e) => changeSort(e.target.value)}>
                  <option value="name">име</option>
                  <option value="registrationNumber">рег. номер</option>
                  <option value="status">статус</option>
                </select>
              </label>
            )}
          </div>

          {total > 0 && (
            <div className="card">
              <table className="results-table registry-results">
                <thead>
                  <tr>
                    <th>Рег. номер</th>
                    <th>Вид</th>
                    <th>Име/наименование</th>
                    <th>Възложител</th>
                    <th>Сфера / област</th>
                    <th>Статус</th>
                  </tr>
                </thead>
                <tbody>
                  {rows.map((r) => {
                    const open = () =>
                      navigate(`/registry/${encodeURIComponent(r.registrationNumber)}`, {
                        state: { from: location.pathname + location.search, fromState: location.state },
                      });
                    return (
                      <tr
                        key={r.registrationNumber}
                        className="clickable-row"
                        role="button"
                        tabIndex={0}
                        aria-label={`Отвори партида ${r.registrationNumber}`}
                        onClick={open}
                        onKeyDown={(e) => {
                          if (e.target !== e.currentTarget) return;
                          if (e.key === "Enter" || e.key === " ") {
                            e.preventDefault();
                            open();
                          }
                        }}
                      >
                        <td className="reg-number nowrap">{r.registrationNumber}</td>
                        <td>{ENTRY_TYPE_LABELS[r.entryType] || r.entryType}</td>
                        <td>
                          <div className="name-cell">
                            <span className="avatar-dot">
                              <Icon
                                name={r.entryType === "LEGAL_ENTITY" ? "building" : "person"}
                                size={15}
                              />
                            </span>
                            {r.name}
                          </div>
                        </td>
                        <td>
                          {r.principalName
                            ? `${r.principalName}${r.principalRegistrationCode ? ` (${r.principalRegistrationCode})` : ""}${r.principalCountry ? `, ${r.principalCountry}` : ""}`
                            : "—"}
                        </td>
                        <td>
                          <div className="chip-list">
                            {(r.policyAreaCodes || []).map((c) => (
                              <span key={`p-${c}`} className="chip">
                                {policyAreaName(c)}
                              </span>
                            ))}
                            {(r.areaOfInterestCodes || []).map((c) => (
                              <span key={`a-${c}`} className="chip">
                                {areaOfInterestName(c)}
                              </span>
                            ))}
                          </div>
                        </td>
                        <td>
                          <StatusBadge
                            label={STATUS_LABELS[r.status] || r.status}
                            tone={r.status === "REGISTERED" ? "success" : "neutral"}
                          />
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>

              <Pagination page={page} pageCount={pageCount} onChange={goToPage} />
            </div>
          )}

          {total > 0 && pageCount > 1 && (
            <p className="foot-note">
              Подредбата важи за текущата страница ({rows.length} от {total}).
            </p>
          )}
        </>
      )}
    </section>
  );
}

