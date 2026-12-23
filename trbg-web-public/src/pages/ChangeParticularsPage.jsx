import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { Link, useParams } from "react-router-dom";
import { registryRecords } from "../api/registryRecords";
import NomenclatureMultiSelect from "../components/NomenclatureMultiSelect";
import { PHONE_PATTERN, maskPhone } from "../utils/phoneMask";
import { usePageHeader } from "../components/PageHeaderContext";

// Заключванията тук огледално следват бекенда (RegistryRecordController.applyChange/
// applyPrincipalChange) — кое поле е редактируемо зависи от вида идентификатор/държава
// по регистрация (RegiX го потвърждава), не от волята на потребителя. Ако разминат,
// бекендът е меродавен — тук е само UX (скрива/показва полета).
const VERIFIABLE_ID_TYPES = ["EGN", "LNZ", "LNCH"];
const hasVerifiableIdentifier = (identifierType) => VERIFIABLE_ID_TYPES.includes((identifierType || "").toUpperCase());
const isRegixConfirmed = (source) => (source || "").toUpperCase() === "REGIX";
// Бекендът заключва по "BG".equalsIgnoreCase(...) — сравнението тук трябва да е също
// case-insensitive, иначе разминаване в регистъра на буквите показва редактируемо поле,
// което бекендът мълчаливо ще заключи (без грешка, само без ефект).
const isBg = (registrationCountry) => (registrationCountry || "").toUpperCase() === "BG";

export default function ChangeParticularsPage() {
  usePageHeader("Промяна на обстоятелства", "Актуализация по чл. 5, ал. 8 от Наредбата");
  const { id } = useParams();
  const [record, setRecord] = useState(null);
  const [form, setForm] = useState(null);
  const [editableRepresentatives, setEditableRepresentatives] = useState([]);
  const [principalForm, setPrincipalForm] = useState(null);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState(null);
  const [saved, setSaved] = useState(false);
  const [policyAreas, setPolicyAreas] = useState([]);
  const [areaOfInterest, setAreaOfInterest] = useState([]);

  useEffect(() => {
    registryRecords
      .findById(id)
      .then((r) => {
        setRecord(r);
        setForm({
          givenName: r.person?.givenName || "",
          middleName: r.person?.middleName || "",
          familyName: r.person?.familyName || "",
          companyName: r.identity?.companyName || "",
          email: r.email || "",
          mobilePhone: r.mobilePhone || "",
          numPersons: r.numPersons ?? "",
        });
        setEditableRepresentatives(
          (r.representatives || [])
            .filter((rep) => !isRegixConfirmed(rep.source) && !hasVerifiableIdentifier(rep.identifierType))
            // За чужденец без ЕГН/ЛНЧ идентификаторът е датата на раждане и може да се повтаря —
            // редът се различава по key, а сървърът го намира по предишните имена (original).
            .map((rep, key) => ({
              ...rep,
              key,
              original: { givenName: rep.givenName, middleName: rep.middleName, familyName: rep.familyName },
            }))
        );
        if (r.principal) {
          setPrincipalForm({
            type: r.principal.type,
            givenName: r.principal.naturalPerson?.givenName || "",
            middleName: r.principal.naturalPerson?.middleName || "",
            familyName: r.principal.naturalPerson?.familyName || "",
            companyName: r.principal.legalPerson?.companyName || "",
          });
        }
        setPolicyAreas(r.policyAreas || []);
        setAreaOfInterest(r.areaOfInterest || []);
      })
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, [id]);

  function removeRepresentative(key) {
    setEditableRepresentatives((reps) => reps.filter((rep) => rep.key !== key));
  }

  function updateRepresentativeField(key, field, value) {
    setEditableRepresentatives((reps) => reps.map((rep) => (rep.key === key ? { ...rep, [field]: value } : rep)));
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setError(null);
    if (policyAreas.length === 0) {
      setError("Изберете поне една сфера на дейност.");
      return;
    }
    if (areaOfInterest.length === 0) {
      setError("Изберете поне една област на интерес.");
      return;
    }
    setSubmitting(true);
    try {
      await registryRecords.updateParticulars(id, {
        givenName: form.givenName,
        middleName: form.middleName || null,
        familyName: form.familyName,
        email: form.email,
        mobilePhone: form.mobilePhone,
        numPersons: form.numPersons === "" ? null : Number(form.numPersons),
        policyAreas,
        areaOfInterest,
        companyName: form.companyName || null,
        representatives: editableRepresentatives.map((rep) => ({
          identifier: rep.identifier,
          givenName: rep.givenName,
          middleName: rep.middleName || null,
          familyName: rep.familyName,
          original: rep.original,
        })),
        principal: principalForm
          ? {
              givenName: principalForm.givenName || null,
              middleName: principalForm.middleName || null,
              familyName: principalForm.familyName || null,
              companyName: principalForm.companyName || null,
            }
          : null,
      });
      setSaved(true);
    } catch (err) {
      setError(err.message);
    } finally {
      setSubmitting(false);
    }
  }

  if (loading) {
    return (
      <section className="narrow">
        <p>Зареждане…</p>
      </section>
    );
  }

  if (error && !record) {
    return (
      <section className="narrow">
        <FormError>
          {error}
        </FormError>
      </section>
    );
  }

  if (saved) {
    return (
      <section className="narrow">
        <p className="notice">Промяната е записана.</p>
        {record.status === "CORRECTIONS_REQUESTED" && (
          <p>
            Предишната декларация вече не важи — изтеглете новата, подпишете я и я подайте.{" "}
            <Link to={`/account/register/${id}`}>Към декларацията</Link>
          </p>
        )}
        <Link to="/account/registrations" className="button-link">
          Обратно към моите регистрации
        </Link>
      </section>
    );
  }

  const isNatural = record.entryType === "NATURAL_PERSON";
  const nameEditable = isNatural && !hasVerifiableIdentifier(record.person?.identifierType);
  const identityEditable = !isNatural && !isBg(record.identity?.registrationCountry);
  const lockedRepresentatives = (record.representatives || []).filter(
    (rep) => isRegixConfirmed(rep.source) || hasVerifiableIdentifier(rep.identifierType)
  );
  const principalNameEditable =
    principalForm?.type === "NP" && !hasVerifiableIdentifier(record.principal?.naturalPerson?.identifierType);
  const principalIdentityEditable = principalForm?.type === "LP" && !isBg(record.principal?.legalPerson?.registrationCountry);

  return (
    <section className="narrow">
      <p className="lead">
        Партида {record.registrationNumber || record.id}. За промяна на заключени полета (потвърдени от ГРАО/ТР/
        БУЛСТАТ — идентификатор, име при ЕГН/ЛНЧ, наименование при регистрация в България, законни представители)
        се свържете със Сметната палата.
      </p>

      <form className="stacked-form" onSubmit={handleSubmit}>
        {isNatural && (
          nameEditable ? (
            <>
              <label>
                Собствено име
                <input
                  value={form.givenName}
                  onChange={(e) => setForm({ ...form, givenName: e.target.value })}
                  required
                />
              </label>
              <label>
                Презиме/бащино име (по избор)
                <input value={form.middleName} onChange={(e) => setForm({ ...form, middleName: e.target.value })} />
              </label>
              <label>
                Фамилия
                <input
                  value={form.familyName}
                  onChange={(e) => setForm({ ...form, familyName: e.target.value })}
                  required
                />
              </label>
            </>
          ) : (
            <p>
              Име: <strong>{[form.givenName, form.middleName, form.familyName].filter(Boolean).join(" ")}</strong>{" "}
              (заключено — потвърдено от ГРАО по ЕГН/ЛНЧ)
            </p>
          )
        )}

        {!isNatural && (
          identityEditable ? (
            <label>
              Наименование и правна форма
              <input
                value={form.companyName}
                onChange={(e) => setForm({ ...form, companyName: e.target.value })}
                required
              />
            </label>
          ) : (
            <p>
              Наименование: <strong>{form.companyName}</strong> (заключено — потвърдено от Търговския регистър/БУЛСТАТ)
            </p>
          )
        )}

        <label>
          Е-поща
          <input
            type="email"
            inputMode="email"
            autoComplete="email"
            value={form.email}
            onChange={(e) => setForm({ ...form, email: e.target.value })}
            required
          />
        </label>
        <label>
          Мобилен телефон
          <input
            type="tel"
            inputMode="tel"
            autoComplete="tel"
            pattern={PHONE_PATTERN}
            value={form.mobilePhone}
            onChange={(e) => setForm({ ...form, mobilePhone: maskPhone(e.target.value) })}
            required
          />
        </label>
        <label>
          {isNatural
            ? "Брой ангажирани лица, ако сте ЕТ/предприемач (по избор)"
            : "Брой служители/лица, извършващи представителство на интереси"}
          <input
            type="number"
            min={isNatural ? 0 : 1}
            value={form.numPersons}
            onChange={(e) => setForm({ ...form, numPersons: e.target.value })}
            required={!isNatural}
          />
        </label>

        <label htmlFor="policy-areas">
          Сфери на дейност
          <NomenclatureMultiSelect id="policy-areas" type="POLICYAREAS" values={policyAreas} onChange={setPolicyAreas} />
        </label>
        <label htmlFor="area-of-interest">
          Област на интерес
          <NomenclatureMultiSelect id="area-of-interest" type="AREAOFINTEREST" values={areaOfInterest} onChange={setAreaOfInterest} />
        </label>

        {!isNatural && lockedRepresentatives.length > 0 && (
          <div>
            <p>Законни представители (заключени — потвърдени от ТР/БУЛСТАТ):</p>
            <ul>
              {lockedRepresentatives.map((rep, i) => (
                <li key={i}>{[rep.givenName, rep.middleName, rep.familyName].filter(Boolean).join(" ")}</li>
              ))}
            </ul>
          </div>
        )}

        {!isNatural && editableRepresentatives.length > 0 && (
          <div>
            <p>Упълномощени представители (ръчно въведени):</p>
            {editableRepresentatives.map((rep) => (
              <div key={rep.key} className="stacked-form">
                <label>
                  Собствено име
                  <input
                    value={rep.givenName}
                    onChange={(e) => updateRepresentativeField(rep.key, "givenName", e.target.value)}
                    required
                  />
                </label>
                <label>
                  Презиме/бащино име (по избор)
                  <input
                    value={rep.middleName || ""}
                    onChange={(e) => updateRepresentativeField(rep.key, "middleName", e.target.value)}
                  />
                </label>
                <label>
                  Фамилия
                  <input
                    value={rep.familyName}
                    onChange={(e) => updateRepresentativeField(rep.key, "familyName", e.target.value)}
                    required
                  />
                </label>
                <button type="button" onClick={() => removeRepresentative(rep.key)}>
                  Премахни представител
                </button>
              </div>
            ))}
          </div>
        )}

        {principalForm && (
          <div>
            <p>Възложител:</p>
            {principalForm.type === "NP" ? (
              principalNameEditable ? (
                <>
                  <label>
                    Собствено име на возложителя
                    <input
                      value={principalForm.givenName}
                      onChange={(e) => setPrincipalForm({ ...principalForm, givenName: e.target.value })}
                      required
                    />
                  </label>
                  <label>
                    Презиме/бащино име (по избор)
                    <input
                      value={principalForm.middleName}
                      onChange={(e) => setPrincipalForm({ ...principalForm, middleName: e.target.value })}
                    />
                  </label>
                  <label>
                    Фамилия на возложителя
                    <input
                      value={principalForm.familyName}
                      onChange={(e) => setPrincipalForm({ ...principalForm, familyName: e.target.value })}
                      required
                    />
                  </label>
                </>
              ) : (
                <p>
                  <strong>
                    {[principalForm.givenName, principalForm.middleName, principalForm.familyName].filter(Boolean).join(" ")}
                  </strong>{" "}
                  (заключено — потвърдено от ГРАО по ЕГН/ЛНЧ)
                </p>
              )
            ) : principalIdentityEditable ? (
              <label>
                Наименование и правна форма на возложителя
                <input
                  value={principalForm.companyName}
                  onChange={(e) => setPrincipalForm({ ...principalForm, companyName: e.target.value })}
                  required
                />
              </label>
            ) : (
              <p>
                <strong>{principalForm.companyName}</strong> (заключено — потвърдено от Търговския регистър/БУЛСТАТ)
              </p>
            )}
          </div>
        )}

        {error && (
          <FormError>
            {error}
          </FormError>
        )}
        <button type="submit" disabled={submitting}>
          {submitting ? "Записване…" : "Запази промяната"}
        </button>
      </form>
    </section>
  );
}
