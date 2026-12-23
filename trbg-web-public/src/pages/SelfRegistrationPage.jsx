import { useEffect, useRef, useState } from "react";
import FormError from "../components/FormError";
import { Link, useParams } from "react-router-dom";
import { registryRecords } from "../api/registryRecords";
import { registryLookups } from "../api/registryLookups";
import { useAuth } from "../auth/AuthContext";
import NomenclatureMultiSelect from "../components/NomenclatureMultiSelect";
import PersonFields, { EMPTY_PERSON } from "../components/PersonFields";
import EntityIdentityFields, { EMPTY_ENTITY_IDENTITY } from "../components/EntityIdentityFields";
import DraftActRow from "../components/DraftActRow";
import AccordionSection from "../components/AccordionSection";
import StatusBadge from "../components/StatusBadge";
import { ACT_TYPE_CONSULTATION, ACT_TYPE_PARLIAMENT_SIGNATURE } from "../utils/actIdentifierMask";
import { PHONE_PATTERN, maskPhone } from "../utils/phoneMask";
import { fileToBase64 } from "../utils/fileToBase64";
import { usePageHeader } from "../components/PageHeaderContext";
import { useNomenclatureName } from "../hooks/useNomenclatureName";

function personPayload(p) {
  return {
    identifierType: p.identifierType,
    identifier: p.identifier,
    givenName: p.givenName,
    middleName: p.middleName ? p.middleName : null,
    familyName: p.familyName,
    // само представителите на ЮЛ го ползват бекенд-страна (RepresentativeRequest.source) —
    // законен (от ТР/БУЛСТАТ) vs упълномощен (ръчно); безобидно за другите (игнорира се).
    source: p.sourceType ?? null,
  };
}

function personDone(p) {
  return Boolean(p.identifierType && p.identifier && p.givenName && p.familyName);
}

function entityIdentityDone(identity) {
  return Boolean(identity.registeringAuthorityName && identity.identifier && identity.companyName);
}

const EMPTY_DRAFT_ACT = { actType: "", actId: "", actLink: "", actDescription: "" };

/** Четим текст+tone за крайния резултат от подаването на декларацията (к5) — вместо суровия
 * enum статус на отделен ред. Само трите статуса, които {@code DeclarationResponse} връща
 * (виж DeclarationController.toResponse). */
const OUTCOME_INFO = {
  REGISTERED: { label: "Вписана", tone: "success", notice: "Партидата е вписана в регистъра (чл. 6, ал. 3 ЗППИ)." },
  UNDER_REVIEW: {
    label: "В процес на проверка",
    tone: "warning",
    notice: "Партидата ще бъде вписана след проверка от длъжностно лице на Сметната палата (чл. 15, ал. 4 ЗППИ).",
  },
  REJECTED: { label: "Отхвърлена", tone: "error" },
};

const EMPTY_NATURAL = { ...EMPTY_PERSON, email: "", mobilePhone: "", numPersons: "" };

const EMPTY_LEGAL = {
  identity: { ...EMPTY_ENTITY_IDENTITY },
  representatives: [{ ...EMPTY_PERSON, sourceType: "MANUAL" }],
  email: "",
  mobilePhone: "",
  numPersons: 1,
};

/**
 * Раздели на формуляра "Вписване в регистъра", представени като accordion (прогресивно
 * разгъване) — Вариант В от UX/UI одита (docs/UX-UI-audit-2026-08.md, раздел 2.4).
 * Текущият раздел е отворен; попълнените се свиват до обобщен ред. Технически най-малката
 * промяна спрямо предишната плоска форма — само визуалната обвивка на съществуващите полета.
 */
function buildSections(entryType) {
  const base = [
    { id: "sec-type", label: "Вид вписване" },
    { id: "sec-identity", label: entryType === "NATURAL_PERSON" ? "Самоличност" : "Идентификация на организацията" },
  ];
  if (entryType === "LEGAL_ENTITY") {
    base.push({ id: "sec-representatives", label: "Представители" });
  }
  base.push(
    { id: "sec-contact", label: "Контакти" },
    { id: "sec-policy", label: "Сфери на дейност" },
    { id: "sec-interest", label: "Област на интерес" },
    { id: "sec-acts", label: "Проекти на актове" },
    { id: "sec-payment", label: "Възмездност" }
  );
  return base;
}

/**
 * Мапва field пътя от бекенд validation грешка (напр. {@code "representatives[0].identifier"},
 * {@code "draftActs[1].actId"}, {@code "identity.identifier"}) към id-то на accordion секцията,
 * в която се намира съответното поле — за да можем при клик върху грешката да отворим и
 * скролнем точно там, вместо потребителят да търси сам кой раздел е сгрешен (к2).
 */
function sectionForField(field) {
  if (field.startsWith("person") || field.startsWith("identity")) return "sec-identity";
  if (field.startsWith("representatives")) return "sec-representatives";
  if (field === "email" || field === "mobilePhone" || field === "numPersons") return "sec-contact";
  if (field.startsWith("policyAreas")) return "sec-policy";
  if (field.startsWith("areaOfInterest")) return "sec-interest";
  if (field.startsWith("draftActs")) return "sec-acts";
  if (field.startsWith("principal")) return "sec-payment";
  return null;
}

/** ЕГН/ЛНЧ съкратено до първите 6 цифри ("771115••••") — като MaskedIdentifier, но без "покажи". */
const maskIdentifier = (id) => (id && id.length > 6 ? `${id.slice(0, 6)}••••` : id);

export default function SelfRegistrationPage() {
  usePageHeader("Вписване в регистъра", "Декларация по чл. 13-14 ЗППИ");
  const { session } = useAuth();
  const policyAreaName = useNomenclatureName("POLICYAREAS");
  const areaOfInterestName = useNomenclatureName("AREAOFINTEREST");
  // Resume на недовършена (DRAFT) партида — идва от "Подай декларация" в "Моите
  // регистрации" (/account/register/:id). Стъпка 1 вече е подадена (партидата
  // съществува в бекенда), затова зареждаме вече въведените данни и скачаме
  // директно на стъпка "declaration", вместо да караме потребителя да въвежда
  // всичко отначало.
  const { id: resumeId } = useParams();
  const [loadingDraft, setLoadingDraft] = useState(Boolean(resumeId));
  const [loadError, setLoadError] = useState(null);
  const [loadedStatus, setLoadedStatus] = useState(null);
  const [entryType, setEntryType] = useState("NATURAL_PERSON");
  const [naturalForm, setNaturalForm] = useState(EMPTY_NATURAL);
  const [legalForm, setLegalForm] = useState(EMPTY_LEGAL);

  const [policyAreas, setPolicyAreas] = useState([]);
  const [areaOfInterest, setAreaOfInterest] = useState([]);
  const [draftActs, setDraftActs] = useState([{ ...EMPTY_DRAFT_ACT }]);

  const [declPayFree, setDeclPayFree] = useState("FREE");
  const [principalType, setPrincipalType] = useState("NP");
  const [principalNaturalPerson, setPrincipalNaturalPerson] = useState({ ...EMPTY_PERSON });
  const [principalLegalEntity, setPrincipalLegalEntity] = useState({ ...EMPTY_ENTITY_IDENTITY });

  const [step, setStep] = useState("particulars"); // particulars | declaration | done
  const [registryRecordId, setRegistryRecordId] = useState(null);
  const [declaration, setDeclaration] = useState({
    signerFiles: {}, // identifier -> File
    authorizationFile: null,
    attachments: [], // { file, description }
  });
  const [signingReq, setSigningReq] = useState(null); // { signers, hint }
  const [outcome, setOutcome] = useState(null);
  const [previewBusy, setPreviewBusy] = useState(false);
  const [previewError, setPreviewError] = useState(null);
  const [error, setError] = useState(null);
  const [errorFieldErrors, setErrorFieldErrors] = useState([]);
  const [submitting, setSubmitting] = useState(false);
  const [openSection, setOpenSection] = useState("sec-type");
  const [dirty, setDirty] = useState(false);

  const isFirstRender = useRef(true);

  /** Прост "мръсен" флаг — веднъж докоснато поле, до успешно завършено подаване (к3). Не следи
   * дълбока форма-библиотека, само дали нещо във въведените данни се е променило спрямо
   * първоначалния рендер. */
  useEffect(() => {
    if (isFirstRender.current) {
      isFirstRender.current = false;
      return;
    }
    setDirty(true);
  }, [
    entryType,
    naturalForm,
    legalForm,
    policyAreas,
    areaOfInterest,
    draftActs,
    declPayFree,
    principalType,
    principalNaturalPerson,
    principalLegalEntity,
    declaration,
  ]);

  /** Предупреждение при напускане на страницата с незапазени промени (к3). */
  useEffect(() => {
    function handleBeforeUnload(e) {
      if (!dirty) {
        return;
      }
      e.preventDefault();
      e.returnValue = "";
    }
    window.addEventListener("beforeunload", handleBeforeUnload);
    return () => window.removeEventListener("beforeunload", handleBeforeUnload);
  }, [dirty]);

  useEffect(() => {
    if (!resumeId) return;
    let cancelled = false;
    registryRecords
      .findById(resumeId)
      .then((record) => {
        if (cancelled) return;
        setLoadedStatus(record.status);
        // DRAFT — недовършено първо подаване; CORRECTIONS_REQUESTED — представителят
        // отстранява указани нередовности и подава наново коригирана декларация/пълномощно.
        if (record.status !== "DRAFT" && record.status !== "CORRECTIONS_REQUESTED") {
          return;
        }
        setEntryType(record.entryType);
        if (record.entryType === "NATURAL_PERSON" && record.person) {
          setNaturalForm({
            ...EMPTY_NATURAL,
            identifierType: record.person.identifierType,
            identifier: record.person.identifier,
            givenName: record.person.givenName,
            middleName: record.person.middleName || "",
            familyName: record.person.familyName,
            email: record.email || "",
            mobilePhone: record.mobilePhone || "",
            numPersons: record.numPersons ?? "",
          });
        } else if (record.entryType === "LEGAL_ENTITY" && record.identity) {
          setLegalForm({
            identity: record.identity,
            representatives:
              record.representatives && record.representatives.length > 0
                ? record.representatives.map((r) => ({ ...r, sourceType: r.source || "MANUAL" }))
                : [{ ...EMPTY_PERSON, sourceType: "MANUAL" }],
            email: record.email || "",
            mobilePhone: record.mobilePhone || "",
            numPersons: record.numPersons || 1,
          });
        }
        setPolicyAreas(record.policyAreas || []);
        setAreaOfInterest(record.areaOfInterest || []);
        setRegistryRecordId(record.id);
        setStep("declaration");
      })
      .catch((err) => !cancelled && setLoadError(err.message))
      .finally(() => !cancelled && setLoadingDraft(false));
    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [resumeId]);

  const sections = buildSections(entryType);
  const errorSections = new Set(errorFieldErrors.map((fe) => sectionForField(fe.field)).filter(Boolean));

  function toggleSection(id) {
    setOpenSection((prev) => (prev === id ? null : id));
  }

  /** Скролва до раздела с id sectionId и премества фокуса върху него (к2) — споделена логика
   * между ръчния клик върху field-грешка и автоматичното отваряне на раздел при неуспешно
   * подаване. Секцията приема програмен фокус чрез tabIndex={-1} (виж AccordionSection.jsx). */
  function focusSection(sectionId) {
    requestAnimationFrame(() => {
      const el = document.getElementById(sectionId);
      el?.scrollIntoView({ behavior: "smooth", block: "start" });
      el?.focus();
    });
  }

  /** При клик върху конкретна field-грешка — отвори раздела, в който е полето, и скролни до него (к2). */
  function goToFieldError(field) {
    const sectionId = sectionForField(field);
    if (!sectionId) {
      return;
    }
    setOpenSection(sectionId);
    focusSection(sectionId);
  }

  function draftActsPayload() {
    return draftActs
      .filter((d) => d.actType && d.actDescription.trim())
      .map((d) => ({
        actType: d.actType,
        actId: d.actId ? d.actId : null,
        actLink: d.actLink ? d.actLink : null,
        actDescription: d.actDescription,
      }));
  }

  function principalDone() {
    if (declPayFree !== "PAY") {
      return true;
    }
    return principalType === "NP" ? personDone(principalNaturalPerson) : entityIdentityDone(principalLegalEntity);
  }

  function isSectionDone(id) {
    switch (id) {
      case "sec-type":
        return true;
      case "sec-identity":
        return entryType === "NATURAL_PERSON" ? personDone(naturalForm) : entityIdentityDone(legalForm.identity);
      case "sec-representatives":
        return legalForm.representatives.every(personDone);
      case "sec-contact":
        return entryType === "NATURAL_PERSON"
          ? Boolean(naturalForm.email && naturalForm.mobilePhone)
          : Boolean(legalForm.email && legalForm.mobilePhone && legalForm.numPersons);
      case "sec-policy":
        return policyAreas.length > 0;
      case "sec-interest":
        return areaOfInterest.length > 0;
      case "sec-acts":
        return draftActsPayload().length > 0;
      case "sec-payment":
        return principalDone();
      default:
        return false;
    }
  }

  function summaryFor(id) {
    switch (id) {
      case "sec-type":
        return entryType === "NATURAL_PERSON" ? "Физическо лице" : "Юридическо лице";
      case "sec-identity":
        return entryType === "NATURAL_PERSON"
          ? `${naturalForm.givenName} ${naturalForm.familyName}`.trim()
          : legalForm.identity.companyName;
      case "sec-representatives":
        return `${legalForm.representatives.length} представител(и)`;
      case "sec-contact":
        return entryType === "NATURAL_PERSON" ? naturalForm.email : legalForm.email;
      case "sec-policy":
        return `${policyAreas.length} избрани`;
      case "sec-interest":
        return `${areaOfInterest.length} избрани`;
      case "sec-acts":
        return `${draftActsPayload().length} добавени`;
      case "sec-payment":
        return declPayFree === "FREE" ? "Безплатно" : "Възмездно";
      default:
        return "";
    }
  }

  function updateDraftAct(index, field, value) {
    setDraftActs((prev) => prev.map((d, i) => (i === index ? { ...d, [field]: value } : d)));
  }

  function updateRepresentative(index, next) {
    setLegalForm((prev) => ({
      ...prev,
      representatives: prev.representatives.map((r, i) => (i === index ? next : r)),
    }));
  }

  /** Празен ръчен ред (нищо въведено) — вижда се само default-но, не значи истински представител. */
  function isBlankRepresentative(r) {
    return !r.identifier && !r.givenName && !r.middleName && !r.familyName;
  }

  /**
   * М09 (RegiX / Търговски регистър, виж backend RegistryLookupsController) връща
   * представляващите с идентификатор + пълно име. Разбиваме името на съставки;
   * маркираме реда като "От Търговски регистър". Ръчно добавените редове с реални данни се
   * запазват; празният default ред се маха — вече има поне един (законен) представител.
   * При ново търсене ({@code null}), при непродена/прекратена фирма и при грешка редовете "От ТР" от
   * предишното търсене се махат (остават само ръчните, или един празен ред).
   */
  function handleCommercialRegisterLookup(result) {
    const usable = Boolean(result && result.found && !result.terminal);
    const reps = !usable
      ? []
      : result.representatives?.length > 0
        ? result.representatives
        : (result.representativeNationalIds ?? []).map((identifier) => ({ identifier, identifierType: "EGN", fullName: "" }));
    if (usable && reps.length === 0) {
      return;
    }
    setLegalForm((prev) => {
      const manualOnes = prev.representatives.filter((r) => r.sourceType !== "REGIX" && !isBlankRepresentative(r));
      const regixOnes = reps.map((rep) => {
        const parts = (rep.fullName ?? "").trim().split(/\s+/).filter(Boolean);
        const identifierType =
          rep.identifierType === "LNCh" || rep.identifierType === "LNZ" ? "LNZ" : rep.identifierType === "OTHER" ? "OTHER" : "EGN";
        return {
          ...EMPTY_PERSON,
          identifierType,
          identifier: rep.identifier ?? "",
          // чужденец без ЕГН/ЛНЧ: ISO дата на раждане от ТР/БУЛСТАТ (празна, ако не е прочетена — въвежда се ръчно)
          registryBirthDate: identifierType === "OTHER" && Boolean(rep.identifier),
          givenName: parts[0] ?? "",
          middleName: parts.length > 2 ? parts[1] : "",
          familyName: parts.length > 2 ? parts.slice(2).join(" ") : parts[1] ?? "",
          sourceType: "REGIX",
        };
      });
      const next = [...regixOnes, ...manualOnes];
      return {
        ...prev,
        representatives: next.length > 0 ? next : [{ ...EMPTY_PERSON, sourceType: "MANUAL" }],
      };
    });
  }

  /** Живо търсене в strategy.bg по номер на консултация (ACTTYPE=NUMOK) — виж к6. */
  async function lookupConsultation(index) {
    await runActLookup(index, () => registryLookups.publicConsultation(draftActs[index].actId));
  }

  /** Живо търсене в parliament.bg по сигнатура на законопроект (ACTTYPE=SIGNNA) — виж к4/к5. */
  async function lookupParliamentBill(index) {
    await runActLookup(index, () => registryLookups.parliamentBill(draftActs[index].actId));
  }

  async function runActLookup(index, fetchResult) {
    const act = draftActs[index];
    if (!act.actId) {
      return;
    }
    updateDraftAct(index, "lookupState", "loading");
    // Само за реда със същия вид и номер — отговор, изпреварен от редакция, не се прилага.
    const apply = (patch) =>
      setDraftActs((prev) =>
        prev.map((d, i) => (i === index && d.actType === act.actType && d.actId === act.actId ? { ...d, ...patch } : d))
      );
    try {
      const result = await fetchResult();
      if (result && result.found) {
        apply({ actLink: result.link, actDescription: result.title, lookupState: "found" });
      } else {
        apply({ lookupState: "not-found" });
      }
    } catch {
      apply({ lookupState: "error" });
    }
  }

  function principalPayload() {
    if (declPayFree !== "PAY") {
      return null;
    }
    return {
      type: principalType,
      naturalPerson: principalType === "NP" ? personPayload(principalNaturalPerson) : null,
      legalPerson: principalType === "LP" ? principalLegalEntity : null,
    };
  }

  async function submitParticulars(e) {
    e.preventDefault();
    setError(null);
    setErrorFieldErrors([]);

    const incomplete = sections.find((s) => !isSectionDone(s.id));
    if (incomplete) {
      setOpenSection(incomplete.id);
      focusSection(incomplete.id);
      const messages = {
        "sec-policy": "Изберете поне една сфера на дейност.",
        "sec-interest": "Изберете поне една област на интерес.",
        "sec-acts": "Добавете поне един проект на акт (вид и допълнителна информация).",
      };
      setError(messages[incomplete.id] || `Моля, попълнете раздел "${incomplete.label}".`);
      return;
    }

    setSubmitting(true);
    try {
      let response;
      const shared = {
        policyAreas,
        areaOfInterest,
        draftActs: draftActsPayload(),
        principal: principalPayload(),
      };
      if (entryType === "NATURAL_PERSON") {
        response = await registryRecords.submitNaturalPerson({
          person: personPayload(naturalForm),
          email: naturalForm.email,
          mobilePhone: naturalForm.mobilePhone,
          numPersons: naturalForm.numPersons ? Number(naturalForm.numPersons) : null,
          ...shared,
        });
      } else {
        response = await registryRecords.submitLegalEntity({
          identity: legalForm.identity,
          representatives: legalForm.representatives.map(personPayload),
          email: legalForm.email,
          mobilePhone: legalForm.mobilePhone,
          numPersons: Number(legalForm.numPersons) || 1,
          ...shared,
        });
      }
      setRegistryRecordId(response.id);
      setStep("declaration");
    } catch (err) {
      setError(err.message);
      const fieldErrors = err.body?.fieldErrors || [];
      setErrorFieldErrors(fieldErrors);
      const firstErrorSection = fieldErrors.length > 0 ? sectionForField(fieldErrors[0].field) : null;
      if (firstErrorSection) {
        setOpenSection(firstErrorSection);
        focusSection(firstErrorSection);
      }
    } finally {
      setSubmitting(false);
    }
  }

  /** Връщане от стъпка "декларация" към данните (бележка на БЦНП): черновата партида се зарязва,
   * въведеното остава във формата и при повторно "Продължи" се създава нова чернова. */
  async function backToParticulars() {
    setError(null);
    setSubmitting(true);
    try {
      await registryRecords.discardDraft(registryRecordId);
      setRegistryRecordId(null);
      setSigningReq(null);
      setDeclaration({ signerFiles: {}, authorizationFile: null, attachments: [] });
      setStep("particulars");
    } catch (err) {
      setError(err.message);
    } finally {
      setSubmitting(false);
    }
  }

  /**
   * Дали текущата сесия (ЕГН/ЛНЧ на логнатия потребител) съвпада с лицето, което вписва
   * партидата — самостоятелно вписващо се ФЛ, или законен представител, посочен в списъка
   * "Представители" на ЮЛ (изтеглени от Търговски регистър или добавени ръчно — самата
   * система не разграничава "законен" от "упълномощен" представител на ниво данни, затова
   * съвпадението е единственият проверим критерий). При match се качва подписаната
   * декларация (self-sign), но без отделно "Пълномощно" — лицето действа от свое име.
   */
  const matchedRepresentative =
    entryType === "LEGAL_ENTITY" ? legalForm.representatives.find((r) => r.identifier === session.username) : null;
  const isSelfMatch =
    entryType === "NATURAL_PERSON"
      ? Boolean(naturalForm.identifier) && naturalForm.identifier === session.username
      : Boolean(matchedRepresentative);

  // Указани нередовности: при непроменени данни стигат само исканите документи (виж DeclarationService#submit).
  const correcting = loadedStatus === "CORRECTIONS_REQUESTED";

  // При влизане в стъпката — кои представляващи трябва да подпишат (spec §2.7).
  useEffect(() => {
    if (step !== "declaration" || !registryRecordId) return;
    registryRecords
      .signingRequirement(registryRecordId)
      .then(setSigningReq)
      .catch((err) => setError(err.message));
  }, [step, registryRecordId]);

  /** Изтегля PDF декларацията за конкретен подписващ (виж DeclarationController#preview) —
   * подписва се извън системата с квалифициран електронен подпис и се качва обратно; печатът в
   * генерирания PDF е засега dev-mock (не е реален криптографски подпис). */
  async function handlePreviewDeclaration(signerIdentifier, rowNumber) {
    setPreviewBusy(true);
    setPreviewError(null);
    try {
      const response = await registryRecords.previewDeclaration(registryRecordId, signerIdentifier);
      const blob = await response.blob();
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      // Само първите 6 цифри на ЕГН/ЛНЧ в името; номерът на реда го прави уникален.
      link.download = `declaracia-${rowNumber}-${signerIdentifier.slice(0, 6)}.pdf`;
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      setPreviewError(err.message);
    } finally {
      setPreviewBusy(false);
    }
  }

  const attachmentSeq = useRef(0); // стабилен ключ на ред (crypto.randomUUID иска HTTPS)
  const MAX_ATTACHMENTS = 5;
  const MAX_FILE_BYTES = 10 * 1024 * 1024;

  /** Клиентска проверка на PDF до 10 MB; при грешка връща null и показва съобщение. */
  const PDF_ERROR = "Файловете трябва да са PDF с размер до 10 MB.";
  function acceptPdf(file) {
    if (!file) return null;
    if (!(file.type === "application/pdf" || (!file.type && /\.pdf$/i.test(file.name))) || file.size > MAX_FILE_BYTES) {
      setError(PDF_ERROR);
      return null;
    }
    setError((prev) => (prev === PDF_ERROR ? null : prev));
    return file;
  }

  function setAttachment(index, patch) {
    setDeclaration((d) => ({
      ...d,
      attachments: d.attachments.map((a, i) => (i === index ? { ...a, ...patch } : a)),
    }));
  }

  async function submitDeclarations(e) {
    e.preventDefault();
    const signed = Object.entries(declaration.signerFiles).filter(([, f]) => f);
    if (correcting) {
      if (signed.length === 0 && !declaration.authorizationFile && declaration.attachments.length === 0) {
        setError("Приложете поне един документ.");
        return;
      }
    } else if (signed.length === 0) {
      setError("Прикачете поне една подписана декларация.");
      return;
    }
    if (!correcting && !isSelfMatch && !declaration.authorizationFile) {
      setError("Прикачете пълномощното и декларацията.");
      return;
    }
    if (declaration.attachments.some((a) => !a.file)) {
      setError("Всеки допълнителен документ изисква файл.");
      return;
    }
    setSubmitting(true);
    setError(null);
    setErrorFieldErrors([]);
    try {
      const response = await registryRecords.submitDeclaration(registryRecordId, {
        declarations: await Promise.all(
          signed.map(async ([signerIdentifier, f]) => ({ signerIdentifier, documentBase64: await fileToBase64(f) })),
        ),
        authorizationDocumentBase64: isSelfMatch || !declaration.authorizationFile ? null : await fileToBase64(declaration.authorizationFile),
        attachments: await Promise.all(
          declaration.attachments.map(async (a) => ({
            description: a.description.trim() || null,
            documentBase64: await fileToBase64(a.file),
          })),
        ),
      });
      setOutcome(response);
      setStep("done");
      setDirty(false);
    } catch (err) {
      setError(err.message);
    } finally {
      setSubmitting(false);
    }
  }

  /** Общ блок на стъпка 2: декларация за всеки представляващ + допълнителни документи. */
  const declarationFields = (
    <>
      {correcting && <h2>Нова декларация — само ако данните са променени</h2>}
      {signingReq?.hint && <p className="notice notice-info">{signingReq.hint}</p>}
      {previewError && <FormError>{previewError}</FormError>}
      <table className="results-table">
        <thead>
          <tr>
            <th>Подписващ</th>
            <th>Декларация</th>
            <th>Подписан файл (PDF)</th>
          </tr>
        </thead>
        <tbody>
          {(signingReq?.signers || []).map((signer, index) => (
            <tr key={signer.identifier}>
              <td>
                {signer.fullName} <span className="mono">({maskIdentifier(signer.identifier)})</span>
              </td>
              <td>
                <button
                  type="button"
                  className="download-button"
                  disabled={previewBusy}
                  onClick={() => handlePreviewDeclaration(signer.identifier, index + 1)}
                >
                  {previewBusy ? "Генериране…" : "Свали декларация"}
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
                    setDeclaration((d) => ({ ...d, signerFiles: { ...d.signerFiles, [signer.identifier]: file } }));
                  }}
                />
              </td>
            </tr>
          ))}
        </tbody>
      </table>

      <fieldset>
        <legend>Допълнителни документи{correcting ? "" : " (по желание)"}</legend>
        {declaration.attachments.map((a, i) => (
          <div key={a.id} className="row-actions">
            <input
              type="file"
              accept="application/pdf"
              aria-label="Допълнителен документ"
              onChange={(e) => {
                const file = acceptPdf(e.target.files[0]);
                if (!file) e.target.value = "";
                setAttachment(i, { file });
              }}
            />
            <input
              type="text"
              maxLength={256}
              placeholder="Описание (по избор)"
              aria-label="Описание на документа"
              value={a.description}
              onChange={(e) => setAttachment(i, { description: e.target.value })}
            />
            <button
              type="button"
              onClick={() =>
                setDeclaration((d) => ({ ...d, attachments: d.attachments.filter((_, j) => j !== i) }))
              }
            >
              Премахни
            </button>
          </div>
        ))}
        <button
          type="button"
          disabled={declaration.attachments.length >= MAX_ATTACHMENTS}
          onClick={() =>
            setDeclaration((d) => ({ ...d, attachments: [...d.attachments, { id: ++attachmentSeq.current, file: null, description: "" }] }))
          }
        >
          Добави документ
        </button>
      </fieldset>

      {error && <FormError>{error}</FormError>}
      <p className="row-actions">
        {/* Само в текущия поток: при продължена чернова (resumeId) формата не се зарежда изцяло
            (проектите на актове, възмездността), а връщането зарязва черновата — данните биха се загубили. */}
        {!resumeId && (
          <button type="button" className="link-button" disabled={submitting} onClick={backToParticulars}>
            Назад към данните
          </button>
        )}
        <button type="submit" disabled={submitting}>
          {submitting ? "Подаване..." : "Подай"}
        </button>
      </p>
    </>
  );

  if (resumeId && loadingDraft) {
    return (
      <section className="narrow">
        <p>Зареждане на партидата…</p>
      </section>
    );
  }

  if (resumeId && loadError) {
    return (
      <section className="narrow">
        <FormError>
          {loadError}
        </FormError>
        <p className="row-actions">
          <Link to="/account/registrations">Към моите регистрации</Link>
        </p>
      </section>
    );
  }

  if (resumeId && loadedStatus && loadedStatus !== "DRAFT" && loadedStatus !== "CORRECTIONS_REQUESTED") {
    return (
      <section className="narrow">
        <p className="notice">Тази партида вече е подадена и не чака декларация.</p>
        <p className="row-actions">
          <Link to={`/account/registrations/${resumeId}`}>Към партидата</Link>
          <Link to="/account/registrations">Към моите регистрации</Link>
        </p>
      </section>
    );
  }

  if (step === "done" && outcome) {
    const outcomeInfo = OUTCOME_INFO[outcome.status] || { label: outcome.status, tone: "neutral" };
    return (
      <section className="narrow">
        <p>
          Статус: <StatusBadge label={outcomeInfo.label} tone={outcomeInfo.tone} />
        </p>
        {outcome.registrationNumber && (
          <p>
            Регистрационен номер: <strong className="reg-number">{outcome.registrationNumber}</strong>
          </p>
        )}
        {outcome.failureReason && <FormError>{outcome.failureReason}</FormError>}
        {outcomeInfo.notice && (
          <p className="notice">
            {outcomeInfo.notice}
            {outcome.reviewReason && <> Причина: {outcome.reviewReason}.</>}
          </p>
        )}
        <p className="row-actions">
          <Link to="/account/registrations">Към моите регистрации</Link>
        </p>
      </section>
    );
  }

  return (
    <section className={step === "particulars" ? "medium" : "narrow"}>
      {step === "particulars" && (
        <form className="stacked-form reg-accordion" onSubmit={submitParticulars}>
          <p className="muted">
            Полетата, отбелязани със звездичка (<span className="required-mark" />), са задължителни.
          </p>
          <AccordionSection
              sections={sections}
              openSection={openSection}
              onToggle={toggleSection}
              isSectionDone={isSectionDone}
              summaryFor={summaryFor}
              errorSections={errorSections}
              id="sec-type" label="Вид вписване">
            <label>
              Вид вписване
              <select value={entryType} onChange={(e) => setEntryType(e.target.value)}>
                <option value="NATURAL_PERSON">Физическо лице</option>
                <option value="LEGAL_ENTITY">Юридическо лице</option>
              </select>
            </label>
          </AccordionSection>

          {entryType === "NATURAL_PERSON" ? (
            <AccordionSection
              sections={sections}
              openSection={openSection}
              onToggle={toggleSection}
              isSectionDone={isSectionDone}
              summaryFor={summaryFor}
              errorSections={errorSections}
              id="sec-identity" label="Самоличност">
              <PersonFields value={naturalForm} onChange={setNaturalForm} idPrefix="natural" enableLookup />
            </AccordionSection>
          ) : (
            <>
              <AccordionSection
              sections={sections}
              openSection={openSection}
              onToggle={toggleSection}
              isSectionDone={isSectionDone}
              summaryFor={summaryFor}
              errorSections={errorSections}
              id="sec-identity" label="Идентификация на организацията">
                <EntityIdentityFields
                  value={legalForm.identity}
                  onChange={(identity) => setLegalForm((prev) => ({ ...prev, identity }))}
                  onLookupResult={handleCommercialRegisterLookup}
                />
              </AccordionSection>

              <AccordionSection
              sections={sections}
              openSection={openSection}
              onToggle={toggleSection}
              isSectionDone={isSectionDone}
              summaryFor={summaryFor}
              errorSections={errorSections}
              id="sec-representatives" label="Представители">
                <fieldset>
                  <legend>Представители (законни или упълномощени да представляват организацията)</legend>
                  {legalForm.representatives.map((r, i) => (
                    <div className="repeatable-row" key={i}>
                      <span className="rep-source-badge">
                        {r.sourceType === "REGIX" ? "От Търговски регистър/Булстат" : "Добавен ръчно"}
                      </span>
                      <PersonFields
                        value={r}
                        onChange={(next) => updateRepresentative(i, next)}
                        enableLookup={r.sourceType !== "REGIX"}
                        locked={r.sourceType === "REGIX"}
                      />
                      {r.sourceType !== "REGIX" && legalForm.representatives.length > 1 && (
                        <button
                          type="button"
                          className="remove-row"
                          onClick={() =>
                            setLegalForm({
                              ...legalForm,
                              representatives: legalForm.representatives.filter((_, idx) => idx !== i),
                            })
                          }
                        >
                          Премахни
                        </button>
                      )}
                    </div>
                  ))}
                  <button
                    type="button"
                    className="add-row-button"
                    onClick={() =>
                      setLegalForm({
                        ...legalForm,
                        representatives: [...legalForm.representatives, { ...EMPTY_PERSON, sourceType: "MANUAL" }],
                      })
                    }
                  >
                    + Добави представител
                  </button>
                </fieldset>
              </AccordionSection>
            </>
          )}

          <AccordionSection
              sections={sections}
              openSection={openSection}
              onToggle={toggleSection}
              isSectionDone={isSectionDone}
              summaryFor={summaryFor}
              errorSections={errorSections}
              id="sec-contact" label="Контакти">
            {entryType === "NATURAL_PERSON" ? (
              <>
                <label>
                  Е-поща
                  <input
                    type="email"
                    inputMode="email"
                    name="email"
                    autoComplete="email"
                    value={naturalForm.email}
                    onChange={(e) => setNaturalForm({ ...naturalForm, email: e.target.value })}
                    required
                  />
                </label>
                <label>
                  Мобилен телефон
                  <input
                    type="tel"
                    inputMode="tel"
                    name="mobilePhone"
                    autoComplete="tel"
                    pattern={PHONE_PATTERN}
                    value={naturalForm.mobilePhone}
                    onChange={(e) => setNaturalForm({ ...naturalForm, mobilePhone: maskPhone(e.target.value) })}
                    required
                  />
                </label>
                <label>
                  Брой ангажирани лица, ако сте ЕТ/предприемач (по избор)
                  <input
                    type="number"
                    min="0"
                    value={naturalForm.numPersons}
                    onChange={(e) => setNaturalForm({ ...naturalForm, numPersons: e.target.value })}
                  />
                </label>
              </>
            ) : (
              <>
                <label>
                  Е-поща
                  <input
                    type="email"
                    inputMode="email"
                    name="email"
                    autoComplete="email"
                    value={legalForm.email}
                    onChange={(e) => setLegalForm({ ...legalForm, email: e.target.value })}
                    required
                  />
                </label>
                <label>
                  Мобилен телефон
                  <input
                    type="tel"
                    inputMode="tel"
                    name="mobilePhone"
                    autoComplete="tel"
                    pattern={PHONE_PATTERN}
                    value={legalForm.mobilePhone}
                    onChange={(e) => setLegalForm({ ...legalForm, mobilePhone: maskPhone(e.target.value) })}
                    required
                  />
                </label>
                <label>
                  Брой служители/лица, извършващи представителство на интереси
                  <input
                    type="number"
                    min="1"
                    value={legalForm.numPersons}
                    onChange={(e) => setLegalForm({ ...legalForm, numPersons: e.target.value })}
                    required
                  />
                </label>
              </>
            )}
          </AccordionSection>

          <AccordionSection
              sections={sections}
              openSection={openSection}
              onToggle={toggleSection}
              isSectionDone={isSectionDone}
              summaryFor={summaryFor}
              errorSections={errorSections}
              id="sec-policy" label="Сфери на дейност">
            <label htmlFor="policy-areas">
              Сфери на дейност (изберете поне една)
              <NomenclatureMultiSelect id="policy-areas" type="POLICYAREAS" values={policyAreas} onChange={setPolicyAreas} />
            </label>
          </AccordionSection>

          <AccordionSection
              sections={sections}
              openSection={openSection}
              onToggle={toggleSection}
              isSectionDone={isSectionDone}
              summaryFor={summaryFor}
              errorSections={errorSections}
              id="sec-interest" label="Област на интерес">
            <label htmlFor="area-of-interest">
              Област на интерес — органи по чл. 5 и общински администрации (изберете поне една)
              <NomenclatureMultiSelect id="area-of-interest" type="AREAOFINTEREST" values={areaOfInterest} onChange={setAreaOfInterest} />
            </label>
          </AccordionSection>

          <AccordionSection
              sections={sections}
              openSection={openSection}
              onToggle={toggleSection}
              isSectionDone={isSectionDone}
              summaryFor={summaryFor}
              errorSections={errorSections}
              id="sec-acts" label="Проекти на актове">
            <fieldset>
              <legend>Проекти на актове по чл. 3, ал. 1 ЗППИ, по които се осъществява представителство</legend>
              {draftActs.map((d, i) => (
                <DraftActRow
                  key={i}
                  d={d}
                  onUpdate={(field, value) => updateDraftAct(i, field, value)}
                  onRemove={() => setDraftActs(draftActs.filter((_, idx) => idx !== i))}
                  canRemove={draftActs.length > 1}
                  onIdBlur={() => {
                    if (d.actType === ACT_TYPE_CONSULTATION) lookupConsultation(i);
                    if (d.actType === ACT_TYPE_PARLIAMENT_SIGNATURE) lookupParliamentBill(i);
                  }}
                />
              ))}
              <button
                type="button"
                className="add-row-button"
                onClick={() => setDraftActs([...draftActs, { ...EMPTY_DRAFT_ACT }])}
              >
                + Добави проект на акт
              </button>
            </fieldset>
          </AccordionSection>

          <AccordionSection
              sections={sections}
              openSection={openSection}
              onToggle={toggleSection}
              isSectionDone={isSectionDone}
              summaryFor={summaryFor}
              errorSections={errorSections}
              id="sec-payment" label="Възмездност">
            <fieldset>
              <legend>Декларация за възмездност</legend>
              <label>
                Представителството на интереси се осъществява
                <select value={declPayFree} onChange={(e) => setDeclPayFree(e.target.value)}>
                  <option value="FREE">Безплатно</option>
                  <option value="PAY">Срещу заплащане</option>
                </select>
              </label>

              {declPayFree === "PAY" && (
                <>
                  <label>
                    Възложителят е
                    <select value={principalType} onChange={(e) => setPrincipalType(e.target.value)}>
                      <option value="NP">Физическо лице</option>
                      <option value="LP">Юридическо лице</option>
                    </select>
                  </label>
                  {principalType === "NP" ? (
                    <PersonFields
                      value={principalNaturalPerson}
                      onChange={setPrincipalNaturalPerson}
                      idPrefix="principal"
                      enableLookup
                    />
                  ) : (
                    <EntityIdentityFields value={principalLegalEntity} onChange={setPrincipalLegalEntity} />
                  )}
                </>
              )}
            </fieldset>
          </AccordionSection>

          {error && errorFieldErrors.length === 0 && (
            <FormError>
              {error}
            </FormError>
          )}
          {error && errorFieldErrors.length > 0 && (
            <div className="error-list" role="alert">
              <FormError>Невалидни данни — натиснете, за да отидете до полето:</FormError>
              <ul className="error-list-items">
                {errorFieldErrors.map((fe, idx) => (
                  <li key={idx}>
                    <button type="button" className="error-list-item" onClick={() => goToFieldError(fe.field)}>
                      <span className="error-badge" aria-hidden="true">
                        !
                      </span>
                      {fe.message}
                    </button>
                  </li>
                ))}
              </ul>
            </div>
          )}
          <button type="submit" disabled={submitting}>
            {submitting ? "Изпращане..." : "Продължи към декларация"}
          </button>
        </form>
      )}

      {step === "declaration" && correcting && (
        <p className="notice notice-warn">
          Длъжностното лице е указало нередовности по партидата. Пълният текст на указанията е в{" "}
          <Link to="/account/inbox">Съобщения</Link>. Партидата се връща при него за нов
          преглед, след като подадете исканото:
          <br />
          <strong>Само липсващи документи</strong> — добавете ги по-долу и подайте. Подписаната по-рано
          декларация{isSelfMatch ? "" : " и пълномощното"} и приложените документи остават в сила, нов подпис не е нужен.
          <br />
          <strong>Грешни данни</strong> — първо ги{" "}
          <Link to={`/account/registrations/${registryRecordId}/particulars`}>поправете</Link>, после изтеглете новата
          декларация, подпишете я с квалифициран електронен подпис и я приложете{isSelfMatch ? "" : " заедно с пълномощното"}.
        </p>
      )}

      {step === "declaration" && isSelfMatch && (
        <form className="stacked-form" onSubmit={submitDeclarations}>
          <p className="notice notice-info">
            Партида: {registryRecordId}. Влезли сте с ЕГН/ЛНЧ, което съвпада с{" "}
            {entryType === "NATURAL_PERSON" ? "вписващото се лице" : "посочен представител на организацията"}
            {correcting ? "." : " — изтеглете декларацията, подпишете я с квалифициран електронен подпис, след което я качете."}
          </p>
          <dl className="detail-list">
            <dt>Вид вписване</dt>
            <dd>{entryType === "NATURAL_PERSON" ? "Физическо лице" : "Юридическо лице"}</dd>
            {entryType === "NATURAL_PERSON" ? (
              <>
                <dt>Име</dt>
                <dd>{`${naturalForm.givenName} ${naturalForm.middleName} ${naturalForm.familyName}`.replace(/\s+/g, " ").trim()}</dd>
                <dt>ЕГН/ЛНЧ</dt>
                <dd className="mono">{naturalForm.identifier}</dd>
                <dt>Е-поща</dt>
                <dd>{naturalForm.email}</dd>
              </>
            ) : (
              <>
                <dt>Наименование</dt>
                <dd>{legalForm.identity.companyName}</dd>
                <dt>ЕИК/БУЛСТАТ</dt>
                <dd className="mono">{legalForm.identity.identifier}</dd>
                <dt>Декларирам като</dt>
                <dd>
                  {`${matchedRepresentative?.givenName || ""} ${matchedRepresentative?.familyName || ""}`.trim()} (
                  {session.username})
                </dd>
              </>
            )}
            <dt>Сфери на дейност</dt>
            <dd>{policyAreas.map(policyAreaName).join(", ")}</dd>
            <dt>Област на интерес</dt>
            <dd>{areaOfInterest.map(areaOfInterestName).join(", ")}</dd>
          </dl>
          {declarationFields}
        </form>
      )}

      {step === "declaration" && !isSelfMatch && (
        <form className="stacked-form" onSubmit={submitDeclarations}>
          {!correcting && <p className="notice notice-warn">
            На база подадената информация се установи, че вписването се подава от Ваше име за друго лице, затова
            вписването изисква упълномощено лице. Моля прикачете пълномощно и декларация, подписана с квалифициран
            електронен подпис в pdf (PAdES) формат.
          </p>}

          <dl className="detail-list">
            <dt>Вид вписване</dt>
            <dd>{entryType === "NATURAL_PERSON" ? "Физическо лице" : "Юридическо лице"}</dd>
            {entryType === "NATURAL_PERSON" ? (
              <>
                <dt>Име</dt>
                <dd>{`${naturalForm.givenName} ${naturalForm.middleName} ${naturalForm.familyName}`.replace(/\s+/g, " ").trim()}</dd>
                <dt>ЕГН/ЛНЧ</dt>
                <dd className="mono">{naturalForm.identifier}</dd>
                <dt>Е-поща</dt>
                <dd>{naturalForm.email}</dd>
              </>
            ) : (
              <>
                <dt>Наименование</dt>
                <dd>{legalForm.identity.companyName}</dd>
                <dt>ЕИК/БУЛСТАТ</dt>
                <dd className="mono">{legalForm.identity.identifier}</dd>
              </>
            )}
            <dt>Сфери на дейност</dt>
            <dd>{policyAreas.map(policyAreaName).join(", ")}</dd>
            <dt>Област на интерес</dt>
            <dd>{areaOfInterest.map(areaOfInterestName).join(", ")}</dd>
          </dl>

          <label>
            Пълномощно (файл, PDF){correcting ? " — ако се иска ново или данните са променени" : ""}
            <input
              type="file"
              accept="application/pdf"
              onChange={(e) => {
                const file = acceptPdf(e.target.files[0]);
                if (!file) e.target.value = "";
                setDeclaration((d) => ({ ...d, authorizationFile: file }));
              }}
              required={!correcting}
            />
          </label>
          {declarationFields}
        </form>
      )}
    </section>
  );
}
