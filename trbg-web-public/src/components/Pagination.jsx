import Icon from "./Icon";

/** До 5 номера на страници, центрирани около текущата. */
function pageWindow(page, pageCount) {
  const from = Math.max(0, Math.min(page - 2, pageCount - 5));
  const to = Math.min(pageCount, from + 5);
  const out = [];
  for (let i = from; i < to; i++) out.push(i);
  return out;
}

/** Странициране под таблица с резултати; {@code page} е от 0. Скрито при една страница. */
export default function Pagination({ page, pageCount, onChange }) {
  if (pageCount <= 1) return null;
  return (
    <nav className="pagination" aria-label="Странициране на резултатите">
      <button
        type="button"
        className="page-btn"
        disabled={page === 0}
        onClick={() => onChange(page - 1)}
        aria-label="Предишна страница"
      >
        <Icon name="chevron" size={14} className="flip" />
      </button>
      {pageWindow(page, pageCount).map((i) => (
        <button
          key={i}
          type="button"
          className={"page-btn" + (i === page ? " active" : "")}
          aria-current={i === page ? "page" : undefined}
          aria-label={`Страница ${i + 1}`}
          onClick={() => onChange(i)}
        >
          {i + 1}
        </button>
      ))}
      <button
        type="button"
        className="page-btn"
        disabled={page >= pageCount - 1}
        onClick={() => onChange(page + 1)}
        aria-label="Следваща страница"
      >
        <Icon name="chevron" size={14} />
      </button>
    </nav>
  );
}
