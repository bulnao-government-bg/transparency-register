/** Статус като pill badge (зелен/жълт/червен/син фон) вместо чист текст — matching
 * прототипа (.badge-linked/.badge-unlinked и т.н.). tone по подразбиране "neutral". */
export default function StatusBadge({ label, tone = "neutral" }) {
  return <span className={`badge badge-${tone}`}>{label}</span>;
}
