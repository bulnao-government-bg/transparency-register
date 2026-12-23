import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { Link, useParams } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";
import { registryRecords } from "../api/registryRecords";
import { formatDate, sortByDateDesc } from "../utils/dateFormat";
import { useActTypeName } from "../hooks/useActTypeName";
import { useNomenclatureName } from "../hooks/useNomenclatureName";
import { usePageHeader } from "../components/PageHeaderContext";
import StatusBadge from "../components/StatusBadge";
import MaskedIdentifier from "../components/MaskedIdentifier";
import DeregistrationRequestCard from "../components/DeregistrationRequestCard";

const STATUS_TONE = {
  SUBMITTED: "info",
  UNDER_REVIEW: "warning",
  CORRECTIONS_REQUESTED: "warning",
  REGISTERED: "success",
  SUBMISSION_DATA_DELETED: "error",
  DEREGISTERED: "error",
};

const ENTRY_TYPE_LABELS = {
  NATURAL_PERSON: "Физическо лице",
  LEGAL_ENTITY: "Юридическо лице",
};

const STATUS_LABELS = {
  SUBMITTED: "Заявена",
  UNDER_REVIEW: "В процес на проверка",
  CORRECTIONS_REQUESTED: "Указани нередовности",
  REGISTERED: "Вписана",
  SUBMISSION_DATA_DELETED: "Заличени заявени данни",
  DEREGISTERED: "Заличена",
};

/**
 * Изглед само за преглед на собствена партида — отделен от "Промяна на обстоятелства"
 * (редакция) и "Проекти на актове" (добавяне), за да не се налага влизане в режим на
 * редакция само за да се погледнат данните (UX преглед, к1).
 */
export default function RegistrationDetailPage() {
  const { id } = useParams();
  const actTypeName = useActTypeName();
  const [record, setRecord] = useState(null);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    registryRecords
      .findById(id)
      .then(setRecord)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, [id]);

  if (loading) {
    return (
      <section className="narrow">
        <p>Зареждане...</p>
      </section>
    );
  }

  if (error || !record) {
    return (
      <section className="narrow">
        <FormError>
          {error || "Партидата не е намерена."}
        </FormError>
        <Link to="/account/registrations">Обратно към списъка</Link>
      </section>
    );
  }

  const isNatural = record.entryType === "NATURAL_PERSON";
  const displayName = isNatural
    ? [record.person?.givenName, record.person?.middleName, record.person?.familyName].filter(Boolean).join(" ")
    : record.identity?.companyName;

  return (
    <RegistrationDetailContent record={record} displayName={displayName} isNatural={isNatural} actTypeName={actTypeName} />
  );
}

function RegistrationDetailContent({ record, displayName, isNatural, actTypeName }) {
  const { session } = useAuth();
  usePageHeader(displayName || "Партида", record.registrationNumber ? `Рег. № ${record.registrationNumber}` : "");
  const policyAreaName = useNomenclatureName("POLICYAREAS");
  const areaOfInterestName = useNomenclatureName("AREAOFINTEREST");
  const sortedDraftActs = sortByDateDesc(record.draftActs || [], (d) => d.declaredAt);
  const [downloadingCertificate, setDownloadingCertificate] = useState(false);
  const [downloadError, setDownloadError] = useState(null);
  const [deregistered, setDeregistered] = useState(false);

  async function handleDownloadCertificatePdf() {
    setDownloadingCertificate(true);
    setDownloadError(null);
    try {
      const response = await registryRecords.downloadCertificatePdf(record.id);
      const blob = await response.blob();
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `udostoverenie-${record.registrationNumber}.pdf`;
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      setDownloadError(err.message);
    } finally {
      setDownloadingCertificate(false);
    }
  }

  return (
    <section className="narrow">
      <div className="detail-card">
        <p className="muted">
          Партида {record.registrationNumber} на Представител на интереси {displayName}. Може да
          редактирате данните за контакт, сферите на дейност и областта на интерес. За промяна на
          идентификатор (ЕГН/ЛНЧ/ЕИК), правна форма или представители се свържете със Сметната палата.
        </p>
        <h2>Основни данни</h2>
        <dl className="detail-list">
          <dt>Вид</dt>
          <dd>{ENTRY_TYPE_LABELS[record.entryType] || record.entryType}</dd>

          <dt>Статус</dt>
          <dd>
            <StatusBadge label={STATUS_LABELS[record.status] || record.status} tone={STATUS_TONE[record.status]} />
          </dd>

          <dt>Регистрационен номер</dt>
          <dd className="reg-number">{record.registrationNumber || "—"}</dd>

          {record.registeredAt && (
            <>
              <dt>Дата на вписване</dt>
              <dd>{formatDate(record.registeredAt)}</dd>
            </>
          )}

          {record.deregisteredAt && (
            <>
              <dt>Дата на заличаване</dt>
              <dd>{formatDate(record.deregisteredAt)}</dd>
            </>
          )}

          <dt>Е-поща</dt>
          <dd>{record.email}</dd>

          <dt>Мобилен телефон</dt>
          <dd>{record.mobilePhone}</dd>

          {record.numPersons != null && (
            <>
              <dt>{isNatural ? "Брой ангажирани лица" : "Брой служители/лица"}</dt>
              <dd>{record.numPersons}</dd>
            </>
          )}

          {!isNatural && record.identity && (
            <>
              <dt>ЕИК</dt>
              <dd>{record.identity.identifier}</dd>
            </>
          )}

          <dt>Сфери на дейност</dt>
          <dd>{record.policyAreas?.map(policyAreaName).join(", ") || "—"}</dd>

          <dt>Област на интерес</dt>
          <dd>{record.areaOfInterest?.map(areaOfInterestName).join(", ") || "—"}</dd>
        </dl>
      </div>

      {record.principal && (
        <div className="detail-card">
          <h2>Възложител</h2>
          <dl className="detail-list">
            {record.principal.type === "NP" ? (
              <>
                <dt>Име</dt>
                <dd>
                  {[record.principal.naturalPerson?.givenName, record.principal.naturalPerson?.middleName, record.principal.naturalPerson?.familyName]
                    .filter(Boolean)
                    .join(" ")}
                </dd>
                <dt>{record.principal.naturalPerson?.identifierType || "ЕГН/ЛНЧ"}</dt>
                <dd><MaskedIdentifier value={record.principal.naturalPerson?.identifier} /></dd>
              </>
            ) : (
              <>
                <dt>Наименование</dt>
                <dd>{record.principal.legalPerson?.companyName}</dd>
                <dt>ЕИК/Идентификатор</dt>
                <dd><MaskedIdentifier value={record.principal.legalPerson?.identifier} /></dd>
                <dt>Държава</dt>
                <dd>{record.principal.legalPerson?.registrationCountry || "—"}</dd>
              </>
            )}
          </dl>
        </div>
      )}

      {record.representatives?.length > 0 && (
        <div className="detail-card">
          <h2>Представители</h2>
          <ul className="attendee-list">
            {record.representatives.map((p, i) => (
              <li key={i}>
                <span className="name">{[p.givenName, p.middleName, p.familyName].filter(Boolean).join(" ")}</span>
              </li>
            ))}
          </ul>
        </div>
      )}

      {sortedDraftActs.length > 0 && (
        <>
          <h2>Проекти на актове по чл. 3, ал. 1 ЗППИ</h2>
          <div className="card">
            <table className="results-table">
              <thead>
                <tr>
                  <th>Вид</th>
                  <th>Идентификатор</th>
                  <th>Описание</th>
                  <th>Дата на вписване</th>
                </tr>
              </thead>
              <tbody>
                {sortedDraftActs.map((d, i) => (
                  <tr key={i}>
                    <td>{actTypeName(d.actType)}</td>
                    <td>
                      {d.actId ? (
                        d.actLink ? (
                          <a href={d.actLink} target="_blank" rel="noreferrer">
                            {d.actId}
                          </a>
                        ) : (
                          d.actId
                        )
                      ) : (
                        "—"
                      )}
                    </td>
                    <td>{d.actDescription}</td>
                    <td>{d.declaredAt ? formatDate(d.declaredAt) : "—"}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}

      <p className="row-actions" style={{ marginTop: "1.5rem" }}>
        <Link to="/account/registrations">Обратно към списъка</Link>
        {record.status === "CORRECTIONS_REQUESTED" && (
          <>
            <Link to={`/account/registrations/${record.id}/particulars`}>Поправи данните</Link>
            <Link to={`/account/register/${record.id}`}>Подай документи или нова декларация</Link>
          </>
        )}
        {record.status === "REGISTERED" && !deregistered && (
          <>
            <Link to={`/account/registrations/${record.id}/particulars`}>Промяна на обстоятелства</Link>
            <Link to={`/account/registrations/${record.id}/draft-acts`}>Проекти на актове</Link>
            {session.role === "INTEREST_REPRESENTATIVE" && (
              <button
                type="button"
                className="link-button"
                disabled={downloadingCertificate}
                onClick={handleDownloadCertificatePdf}
              >
                {downloadingCertificate ? "Изтегляне…" : "Свали удостоверение (PDF)"}
              </button>
            )}
          </>
        )}
      </p>
      {downloadError && (
        <FormError>
          {downloadError}
        </FormError>
      )}

      {record.status === "REGISTERED" && !deregistered && (
        <DeregistrationRequestCard record={record} onDeregistered={() => setDeregistered(true)} />
      )}
      {deregistered && (
        <p className="notice" role="status" aria-live="polite">
          Партидата е заличена по Ваше заявление.
        </p>
      )}
    </section>
  );
}
