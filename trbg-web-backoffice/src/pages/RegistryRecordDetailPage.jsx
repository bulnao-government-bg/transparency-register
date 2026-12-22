import { useEffect, useState } from "react";
import DeclarationDocuments from "../components/DeclarationDocuments";
import FormError from "../components/FormError";
import { Link, useParams } from "react-router-dom";
import { registryRecords } from "../api/registryRecords";
import { notifications } from "../api/notifications";
import { ENTRY_TYPE_LABELS, STATUS_LABELS } from "../utils/registryLabels";

export default function RegistryRecordDetailPage() {
  const { id } = useParams();
  const [record, setRecord] = useState(null);
  const [inbox, setInbox] = useState([]);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    setLoading(true);
    setError(null);
    Promise.all([registryRecords.findById(id), notifications.byRegistryRecord(id)])
      .then(([r, n]) => {
        setRecord(r);
        setInbox(n);
      })
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, [id]);

  return (
    <section>
      <p>
        <Link to="/review-queue">← Обратно към работния списък</Link>
      </p>
      <h1>Партида</h1>
      {error && (
        <FormError>
          {error}
        </FormError>
      )}
      {loading && <p>Зареждане…</p>}
      {!loading && record && (
        <dl className="detail-list">
          <dt>Идентификатор</dt>
          <dd>{record.id}</dd>
          <dt>Вид</dt>
          <dd>{ENTRY_TYPE_LABELS[record.entryType] || record.entryType}</dd>
          <dt>Статус</dt>
          <dd>{STATUS_LABELS[record.status] || record.status}</dd>
          <dt>Регистрационен номер</dt>
          <dd>{record.registrationNumber || "— (все още не е присвоен)"}</dd>
        </dl>
      )}

      <h2>Документи от подаването</h2>
      <div className="card">
        <DeclarationDocuments registryRecordId={id} />
      </div>

      <h2>Кореспонденция</h2>
      <div className="card">
      <table className="results-table">
        <thead>
          <tr>
            <th>Канал</th>
            <th>Тема</th>
            <th>Изпратено</th>
            <th>Статус</th>
          </tr>
        </thead>
        <tbody>
          {inbox.length === 0 && (
            <tr>
              <td colSpan={4}>Няма съобщения.</td>
            </tr>
          )}
          {inbox.map((n) => (
            <tr key={n.id}>
              <td>{n.channel}</td>
              <td>{n.subject}</td>
              <td>{new Date(n.sentAt).toLocaleString("bg-BG")}</td>
              <td>{n.status}</td>
            </tr>
          ))}
        </tbody>
      </table>
      </div>
    </section>
  );
}
