import { deadlineChipInfo } from "../utils/deadline";

/** Активен индикатор за срок ("остават Х дни" / "просрочено с Х дни") — UX преглед, т. 12. */
export default function DeadlineChip({ deadline }) {
  const info = deadlineChipInfo(deadline);
  if (!info) return null;
  const className = info.tone === "ok" ? "deadline-chip ok" : info.tone === "overdue" ? "deadline-chip overdue" : "deadline-chip";
  return <span className={className}>{info.label}</span>;
}
