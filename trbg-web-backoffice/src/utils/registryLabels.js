// Български етикети за backend enum-ите на партида (RegistryRecord) — споделени между
// ReviewQueuePage и RegistryRecordDetailPage, за да не се разминават при добавяне на нов
// статус/вид занапред.
export const ENTRY_TYPE_LABELS = {
  NATURAL_PERSON: "Физическо лице",
  LEGAL_ENTITY: "Юридическо лице",
};

export const ENTRY_TYPE_SHORT = {
  NATURAL_PERSON: "ФЛ",
  LEGAL_ENTITY: "ЮЛ",
};

// Огледално на bg.bulnao.trbg.m01.domain.RegistrationStatus (чл. 7, ал. 4 от Наредбата).
export const STATUS_LABELS = {
  DRAFT: "Чернова (недовършена)",
  SUBMITTED: "Заявена",
  UNDER_REVIEW: "В процес на проверка",
  CORRECTIONS_REQUESTED: "Указани нередовности",
  REGISTERED: "Вписана",
  SUBMISSION_DATA_DELETED: "Заличени заявени данни",
  DEREGISTERED: "Заличена",
};

export const STATUS_TONE = {
  SUBMITTED: "info",
  UNDER_REVIEW: "info",
  CORRECTIONS_REQUESTED: "warning",
  REGISTERED: "success",
  SUBMISSION_DATA_DELETED: "error",
  DEREGISTERED: "error",
};
