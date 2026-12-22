import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { openData } from "../api/openData";

export default function OpenDataPage() {
  const [datasets, setDatasets] = useState([]);
  const [error, setError] = useState(null);

  useEffect(() => {
    openData
      .catalog()
      .then((data) => setDatasets(Array.isArray(data) ? data : []))
      .catch((err) => setError(err.message));
  }, []);

  return (
    <section className="open-data-page">
      <header className="content-page-head">
        <h1>Отворени данни</h1>
        <p className="content-page-meta">
          Машинночетимо предоставяне на публичните данни от регистъра (чл. 41а–41з ЗДОИ).
        </p>
      </header>

      {error && <FormError>{error}</FormError>}

      <div className="dataset-grid">
        {datasets.map((d) => (
          <article key={d.code} className="dataset-card">
            <h2>{d.title}</h2>
            <p>{d.description}</p>
            <div className="dataset-meta">
              <span className="badge badge-neutral">{d.licenseCode}</span>
              <span>Обновяване: {d.updateFrequency}</span>
            </div>
            <div className="dataset-links">
              {d.downloadPaths.map((path) => (
                <a key={path} href={openData.downloadUrl(path)} className="download-button">
                  {path.endsWith(".json") ? "JSON" : "CSV"}
                </a>
              ))}
            </div>
          </article>
        ))}
      </div>

      <div className="api-note">
        <h2>Програмен достъп</h2>
        <p>
          Каталогът на наборите е достъпен и като JSON:{" "}
          <code>GET /api/v1/open-data/catalog</code> —{" "}
          <a href={openData.downloadUrl("/api/v1/open-data/catalog")} target="_blank" rel="noreferrer">
            отвори
          </a>
          . Всеки набор се генерира при заявка — линковете по-горе винаги връщат актуалните данни.
        </p>
      </div>
    </section>
  );
}
