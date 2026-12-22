import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { useLocation, useNavigate, useParams } from "react-router-dom";
import { publicPortal } from "../api/publicPortal";
import { formatDate } from "../utils/dateFormat";
import { useActTypeName } from "../hooks/useActTypeName";

export default function FootprintPage() {
  const { draftActId } = useParams();
  const actTypeName = useActTypeName();
  const navigate = useNavigate();
  const { key } = useLocation();
  const [idInput, setIdInput] = useState(draftActId || "");
  const [footprint, setFootprint] = useState(null);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(false);

  // Зареждането следва адреса (линк от писмо, назад/напред); key — за повторно търсене на същия идентификатор.
  useEffect(() => {
    setIdInput(draftActId || "");
    if (!draftActId) return;
    let cancelled = false;
    setLoading(true);
    setError(null);
    publicPortal
      .footprint(draftActId)
      .then((data) => !cancelled && setFootprint(data))
      .catch((err) => {
        if (cancelled) return;
        setError(err.message);
        setFootprint(null);
      })
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [draftActId, key]);

  function handleSubmit(e) {
    e.preventDefault();
    const id = idInput.trim();
    if (id) navigate(`/footprint/${encodeURIComponent(id)}`);
  }

  return (
    <section>
      <h1>Законодателен отпечатък</h1>
      <p className="lead">
        Проект на акт (сигнатура от НС/номер на консултация от ПОК) и веригата срещи, допринесли за
        съдържанието му (чл. 9 ЗППИ; чл. 11 от Наредбата).
      </p>

      <form className="search-form" onSubmit={handleSubmit}>
        <input
          type="text"
          value={idInput}
          onChange={(e) => setIdInput(e.target.value)}
          placeholder="Идентификатор на проект на акт"
        />
        <button type="submit" disabled={loading}>
          {loading ? "Търсене..." : "Търси"}
        </button>
      </form>

      {error && <FormError>{error}</FormError>}

      {footprint && (
        <>
          <dl className="detail-list">
            <dt>Вид</dt>
            <dd>{actTypeName(footprint.actType)}</dd>
            {footprint.identifier && (
              <>
                <dt>Идентификатор</dt>
                <dd>{footprint.identifier}</dd>
              </>
            )}
            <dt>Публикация</dt>
            <dd>
              <a href={footprint.publicationUrl} target="_blank" rel="noreferrer">
                {footprint.publicationUrl}
              </a>
            </dd>
          </dl>
          <h2>Свързани срещи</h2>
          <ul>
            {footprint.meetings.length === 0 && <li>Няма свързани срещи.</li>}
            {footprint.meetings.map((m) => (
              <li key={m.meetingNumber}>
                {m.meetingNumber} — {m.authorityBodyCode} — {formatDate(m.meetingDate)} — {m.topic}
              </li>
            ))}
          </ul>
        </>
      )}
    </section>
  );
}
