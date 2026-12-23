import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import FormError from "./FormError";
import { registryRecords } from "../api/registryRecords";
import { useAuth } from "../auth/AuthContext";
import { fileToBase64 } from "../utils/fileToBase64";
import { formatDate } from "../utils/dateFormat";

const MAX_FILE_BYTES = 10 * 1024 * 1024;
const MAX_ATTACHMENTS = 5;
const PDF_ERROR = "Файловете трябва да са PDF с размер до 10 MB.";

function maskIdentifier(id) {
  return id ? `${id.slice(0, 6)}****` : "";
}

/**
 * Заявление за заличаване на вписването по чл. 16, ал. 1 ЗППИ (docs/deregistration.md):
 * проверки П1/П2 → започване (ЮЛ — актуализация на представителите от ТР) → декларация за
 * всеки подписващ, подписана с КЕП → подаване. Подадено от упълномощено лице или при нужда от
 * преценка — при длъжностно лице; иначе заличаването е незабавно.
 */
export default function DeregistrationRequestCard({ record, onDeregistered }) {
  const { session } = useAuth();
  const [overview, setOverview] = useState(null);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const [signerFiles, setSignerFiles] = useState({});
  const [authorizationFile, setAuthorizationFile] = useState(null);
  const [attachments, setAttachments] = useState([]);
  const [acknowledged, setAcknowledged] = useState(false);
  const attachmentSeq = useRef(0);

  function load() {
    return registryRecords.deregistrationRequest(record.id).then(setOverview).catch((err) => setError(err.message));
  }

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [record.id]);

  if (!overview) {
    return error ? <FormError>{error}</FormError> : null;
  }

  const request = overview.request;
  const status = request?.status;
  const isOpen = status === "DRAFT" || status === "UNDER_REVIEW" || status === "CORRECTIONS_REQUESTED";
  const correctionsExpired = status === "CORRECTIONS_REQUESTED" && new Date(request.deadline) < new Date();
  const signable = status === "DRAFT" || (status === "CORRECTIONS_REQUESTED" && !correctionsExpired);
  // При непроменени данни стигат само исканите документи — подписаното вече важи (DeregistrationRequestService#submit).
  const correcting = status === "CORRECTIONS_REQUESTED";
  const isSelf = overview.signers.some((s) => s.identifier === session?.username);

  async function run(action) {
    setBusy(true);
    setError(null);
    try {
      await action();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  function acceptPdf(file) {
    if (!file) return null;
    if (!(file.type === "application/pdf" || (!file.type && /\.pdf$/i.test(file.name))) || file.size > MAX_FILE_BYTES) {
      setError(PDF_ERROR);
      return null;
    }
    return file;
  }

  async function download(signer, index) {
    await run(async () => {
      const response = await registryRecords.previewDeregistration(record.id, signer.identifier);
      const url = URL.createObjectURL(await response.blob());
      const link = document.createElement("a");
      link.href = url;
      link.download = `zalichavane-${index + 1}-${signer.identifier.slice(0, 6)}.pdf`;
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
    });
  }

  async function submit(e) {
    e.preventDefault();
    const signed = Object.entries(signerFiles).filter(([, f]) => f);
    const hasOther = authorizationFile || attachments.some((a) => a.file);
    if (correcting ? signed.length === 0 && !hasOther : signed.length === 0) {
      setError(correcting ? "Приложете поне един документ." : "Прикачете поне една подписана декларация.");
      return;
    }
    if (!correcting && !isSelf && !authorizationFile) {
      setError("Прикачете пълномощно, което изрично обхваща заличаване на вписването.");
      return;
    }
    await run(async () => {
      const response = await registryRecords.submitDeregistration(record.id, {
        declarations: await Promise.all(
          signed.map(async ([signerIdentifier, f]) => ({ signerIdentifier, documentBase64: await fileToBase64(f) })),
        ),
        authorizationDocumentBase64: isSelf || !authorizationFile ? null : await fileToBase64(authorizationFile),
        attachments: await Promise.all(
          attachments.filter((a) => a.file).map(async (a) => ({
            description: a.description.trim() || null,
            documentBase64: await fileToBase64(a.file),
          })),
        ),
      });
      if (response.status === "COMPLETED") {
        onDeregistered();
      } else {
        await load();
      }
    });
  }

  return (
    <div className="detail-card">
      <h2>Заличаване на вписването</h2>
      <p className="muted">
        Можете да заявите заличаване, когато сте преустановили дейността си и в продължение на поне 6 месеца не са
        били налице предпоставките по чл. 13, ал. 1 ЗППИ (чл. 16, ал. 1 ЗППИ). Заличаването е право, не задължение.
      </p>

      {overview.otherActiveRegistrationNumbers.length > 0 && (
        <p className="notice notice-info">
          Заличава се само тази партида. Други Ваши вписани партиди остават:{" "}
          {overview.otherActiveRegistrationNumbers.join(", ")}.
        </p>
      )}

      {!isOpen && !overview.eligibility.eligible && (
        <div className="notice">
          {overview.eligibility.problems.map((p) => (
            <p key={p}>{p}</p>
          ))}
        </div>
      )}

      {!isOpen && overview.eligibility.eligible && (
        <>
          {(status === "EXPIRED" || status === "WITHDRAWN") && (
            <p className="notice">
              Предишното заявление {status === "EXPIRED" ? "отпадна (изтекъл срок по указания)" : "е оттеглено"}.
            </p>
          )}
          <label style={{ display: "flex", alignItems: "center", gap: "0.5rem", margin: "0.75rem 0" }}>
            <input type="checkbox" checked={acknowledged} onChange={(e) => setAcknowledged(e.target.checked)} />
            Разбирам, че след заличаването номерът не може да се ползва за нови срещи, а при ново вписване се
            създава нова партида с нов номер.
          </label>
          <button type="button" disabled={!acknowledged || busy} onClick={() => run(async () => setOverview(await registryRecords.startDeregistration(record.id)))}>
            {busy ? "Проверка…" : "Започни заявление за заличаване"}
          </button>
        </>
      )}

      {status === "UNDER_REVIEW" && (
        <p className="notice notice-info">
          Заявлението е в процес на проверка от длъжностно лице (срок до {formatDate(request.deadline)}). До решението
          вписването остава непроменено.
        </p>
      )}

      {correctionsExpired && (
        <p className="notice notice-warn">
          Срокът за изпълнение на указанията изтече на {formatDate(request.deadline)}. Оттеглете заявлението и започнете
          ново.
        </p>
      )}

      {status === "CORRECTIONS_REQUESTED" && !correctionsExpired && (
        <div className="notice notice-warn">
          <p>Указания за отстраняване на нередовности (срок до {formatDate(request.deadline)}):</p>
          <p style={{ whiteSpace: "pre-wrap" }}>{request.instructions}</p>
          <p>
            Ако се искат само документи, приложете ги и подайте — подписаната декларация{isSelf ? "" : " и пълномощното"} и
            приложеното досега остават в сила. Ако данните по партидата са променени, подпишете и новата декларация. Пълният текст е и в{" "}
            <Link to="/account/inbox">Съобщения</Link>.
          </p>
        </div>
      )}

      {signable && (
        <form className="stacked-form" onSubmit={submit}>
          <p>
            {correcting && "Само ако е нужна нова декларация: "}Изтеглете заявлението-декларация за всеки подписващ, подпишете го с квалифициран електронен подпис (PAdES)
            и го качете.
          </p>
          <table className="results-table">
            <thead>
              <tr>
                <th>Подписващ</th>
                <th>Декларация</th>
                <th>Подписан файл (PDF)</th>
              </tr>
            </thead>
            <tbody>
              {overview.signers.map((signer, index) => (
                <tr key={signer.identifier}>
                  <td>
                    {signer.fullName} <span className="mono">({maskIdentifier(signer.identifier)})</span>
                  </td>
                  <td>
                    <button type="button" className="download-button" disabled={busy} onClick={() => download(signer, index)}>
                      Свали декларация
                    </button>
                  </td>
                  <td>
                    <input
                      type="file"
                      accept="application/pdf"
                      aria-label={`Подписана декларация на ${signer.fullName}`}
                      onChange={(e) => {
                        const file = acceptPdf(e.target.files[0]);
                        if (!file) e.target.value = "";
                        setSignerFiles((f) => ({ ...f, [signer.identifier]: file }));
                      }}
                    />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>

          {!isSelf && (
            <label>
              Пълномощно, изрично обхващащо заличаване (PDF)
              <input
                type="file"
                accept="application/pdf"
                onChange={(e) => {
                  const file = acceptPdf(e.target.files[0]);
                  if (!file) e.target.value = "";
                  setAuthorizationFile(file);
                }}
              />
            </label>
          )}

          <fieldset>
            <legend>Допълнителни документи{correcting ? "" : " (по желание)"}</legend>
            {attachments.map((a, i) => (
              <div key={a.id} className="row-actions">
                <input
                  type="file"
                  accept="application/pdf"
                  aria-label="Допълнителен документ"
                  onChange={(e) => {
                    const file = acceptPdf(e.target.files[0]);
                    if (!file) e.target.value = "";
                    setAttachments((list) => list.map((x, j) => (j === i ? { ...x, file } : x)));
                  }}
                />
                <input
                  type="text"
                  maxLength={256}
                  placeholder="Описание (по избор)"
                  aria-label="Описание на документа"
                  value={a.description}
                  onChange={(e) =>
                    setAttachments((list) => list.map((x, j) => (j === i ? { ...x, description: e.target.value } : x)))
                  }
                />
                <button type="button" onClick={() => setAttachments((list) => list.filter((_, j) => j !== i))}>
                  Премахни
                </button>
              </div>
            ))}
            <button
              type="button"
              disabled={attachments.length >= MAX_ATTACHMENTS}
              onClick={() =>
                setAttachments((list) => [...list, { id: ++attachmentSeq.current, file: null, description: "" }])
              }
            >
              Добави документ
            </button>
          </fieldset>

          <div className="row-actions">
            <button type="submit" className="button-danger" disabled={busy}>
              {busy ? "Подаване…" : "Подай заявлението за заличаване"}
            </button>
          </div>
        </form>
      )}

      {isOpen && (
        <p className="row-actions">
          <button
            type="button"
            className="link-button"
            disabled={busy}
            onClick={() => run(async () => { await registryRecords.withdrawDeregistration(record.id); await load(); })}
          >
            Оттегли заявлението
          </button>
        </p>
      )}

      {error && <FormError>{error}</FormError>}
    </div>
  );
}
