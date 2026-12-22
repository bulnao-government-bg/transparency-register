import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import FormError from "../components/FormError";
import { institutionRepresentatives } from "../api/institutionRepresentatives";
import { usePageHeader } from "../components/PageHeaderContext";
import { formatDate } from "../utils/dateFormat";

const ENTRY_TYPE_LABELS = { NATURAL_PERSON: "Физическо лице", LEGAL_ENTITY: "Юридическо лице" };

/** Вписаните представители на интереси, посочили институцията като област на интерес —
 * за информиране и покани по чл. 17, ал. 1, т. 1–2 ЗППИ. */
export default function InstitutionRepresentativesPage() {
  usePageHeader(
    "Представители по моята институция",
    "Вписани представители на интереси, посочили институцията като област на интерес (чл. 17, ал. 1 ЗППИ)"
  );
  const [list, setList] = useState([]);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);
  const [downloading, setDownloading] = useState(false);

  useEffect(() => {
    institutionRepresentatives
      .list()
      .then(setList)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, []);

  async function handleDownload() {
    setDownloading(true);
    setError(null);
    try {
      const response = await institutionRepresentatives.downloadCsv();
      const blob = await response.blob();
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = "predstaviteli.csv";
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(err.message);
    } finally {
      setDownloading(false);
    }
  }

  return (
    <section>
      <p>
        Списъкът служи само за да информирате представителите за подготвяни проекти на нормативни актове
        и да ги каните в работни групи, срещи и други форуми (чл. 17, ал. 1, т. 1–2 ЗППИ). Всяко
        изтегляне се записва в одитния журнал на регистъра.
      </p>
      {error && <FormError>{error}</FormError>}
      <p>
        <button type="button" onClick={handleDownload} disabled={downloading || loading || list.length === 0}>
          {downloading ? "Изтегляне…" : "Изтегли CSV"}
        </button>
      </p>
      {loading ? (
        <p>Зареждане…</p>
      ) : (
        <div className="card">
          <table className="results-table">
            <thead>
              <tr>
                <th>Рег. №</th>
                <th>Вид</th>
                <th>Име / наименование</th>
                <th>Е-поща</th>
                <th>Вписан на</th>
              </tr>
            </thead>
            <tbody>
              {list.length === 0 && (
                <tr>
                  <td colSpan={5}>Няма вписани представители, посочили институцията като област на интерес.</td>
                </tr>
              )}
              {list.map((r) => (
                <tr key={r.registrationNumber}>
                  <td className="mono">
                    <Link to={`/registry/${encodeURIComponent(r.registrationNumber)}`}>{r.registrationNumber}</Link>
                  </td>
                  <td>{ENTRY_TYPE_LABELS[r.entryType] ?? r.entryType}</td>
                  <td>{r.name}</td>
                  <td>{r.email ? <a href={`mailto:${r.email}`}>{r.email}</a> : "—"}</td>
                  <td className="mono">{r.registeredAt ? formatDate(r.registeredAt) : "—"}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
