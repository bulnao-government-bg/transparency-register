/** Статус като pill badge (зелен/жълт/червен/син фон) вместо чист текст — огледално на
 * trbg-web-public/src/components/StatusBadge.jsx. tone по подразбиране "neutral". */
export default function StatusBadge({ label, tone = "neutral" }) {
  return <span className={`badge badge-${tone}`}>{label}</span>;
}
