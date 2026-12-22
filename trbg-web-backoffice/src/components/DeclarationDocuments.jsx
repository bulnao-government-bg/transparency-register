import { useEffect, useState } from "react";
import { reviewQueue } from "../api/reviewQueue";
import FormError from "./FormError";

const GROUPS = [
  { kind: "DECLARATION", title: "Декларации" },
  { kind: "SIGNED_DECLARATION", title: "Декларации" },
  { kind: "AUTHORIZATION", title: "Пълномощно" },
  { kind: "ATTACHMENT", title: "Допълнителни документи" },
];

/** {@code deregistrationRequestId} — документите на заявление за заличаване вместо на вписването. */
export default function DeclarationDocuments({ registryRecordId, deregistrationRequestId }) {
  const [docs, setDocs] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    setDocs(null);
    setError(null);
    (deregistrationRequestId
      ? reviewQueue.listDeregistrationDocuments(deregistrationRequestId)
      : reviewQueue.listDeclarationDocuments(registryRecordId))
      .then(setDocs)
      .catch(() => setError("Неуспешно зареждане на документите."));
  }, [registryRecordId, deregistrationRequestId]);

  async function open(doc, title) {
    setError(null);
    try {
      const response = deregistrationRequestId
        ? await reviewQueue.downloadDeregistrationDocument(deregistrationRequestId, doc.id)
        : await reviewQueue.downloadDeclarationDocument(registryRecordId, doc.id);
      const blob = await response.blob();
      // Сваляне с име по етикета (подписал/описание) — blob, отворен в нов таб, се записва с
      // безсмислено UUID име, а Content-Disposition не важи за blob URL.
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `${title} - ${doc.label || doc.id}`.replace(/[\\/:*?"<>|]+/g, "_") + ".pdf";
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(err.status === 404 ? "Документът не е намерен." : "Неуспешно изтегляне на документа. Опитайте отново.");
    }
  }

  if (error && !docs) return <FormError>{error}</FormError>;
  if (!docs) return <span>Зареждане…</span>;
  if (docs.length === 0) return <span>Няма приложени документи.</span>;

  return (
    <div className="doc-groups">
      {error && <FormError>{error}</FormError>}
      {GROUPS.map(({ kind, title }) => {
        const items = docs.filter((d) => d.kind === kind);
        if (items.length === 0) return null;
        return (
          <div key={kind} className="doc-group">
            <div className="doc-group-title">{title}</div>
            <ul className="doc-list">
              {items.map((d) => (
                <li key={d.id}>
                  <button type="button" className="doc-link" title="Свали (PDF)" onClick={() => open(d, title)}>
                    <span aria-hidden="true">📄</span>
                    <span>{kind === "AUTHORIZATION" ? d.label || title : d.label}</span>
                    {d.signatureValid === false && <span className="muted"> (невалиден подпис)</span>}
                  </button>
                </li>
              ))}
            </ul>
          </div>
        );
      })}
    </div>
  );
}
