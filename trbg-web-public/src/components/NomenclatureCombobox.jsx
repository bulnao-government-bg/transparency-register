import { useEffect, useId, useMemo, useRef, useState } from "react";
import { useNomenclature } from "../hooks/useNomenclature";

/** Затвореният контрол е тесен — дългите имена на институции (AREAOFINTEREST, до ~90 знака)
 * се съкращават с многоточие; пълното име е в tooltip-а и в разгънатия списък. */
const CLOSED_LABEL_MAX = 50;

function shorten(name) {
  return name.length > CLOSED_LABEL_MAX ? name.slice(0, CLOSED_LABEL_MAX).trimEnd() + "…" : name;
}

/**
 * Единичен избор от номенклатура (М11) с търсене в списъка — за случаи, в които
 * обикновен <select> е неизползваем заради обема (напр. „Орган по чл. 5",
 * AREAOFINTEREST, 300+ дълги имена на институции).
 *
 * ARIA combobox модел (WAI-ARIA APG „Combobox with List Autocomplete") — фокусът
 * остава в текстовото поле, стрелките/Enter/Escape управляват предложенията през
 * aria-activedescendant. Огледален по подход на NomenclatureMultiSelect.
 */
export default function NomenclatureCombobox({ type, value, onChange, placeholder = "Търсете по име…" }) {
  const { items, loading } = useNomenclature(type);
  const [query, setQuery] = useState("");
  const [open, setOpen] = useState(false);
  const [activeIndex, setActiveIndex] = useState(-1);
  const listboxId = useId();
  const rootRef = useRef(null);
  const optionRefs = useRef([]);

  const selected = useMemo(() => items.find((i) => i.code === value) || null, [items, value]);
  // На фокус (open) показва пълното име, за да се редактира/чете; иначе — съкратено.
  const inputValue = open ? query : shorten(selected?.name || "");

  const suggestions = useMemo(() => {
    const needle = query.trim().toLowerCase();
    // Редът идва от сървъра (sort_order, после име) — не се пренарежда тук.
    const pool = items.filter((i) => i.code !== value);
    if (!needle) return pool.slice(0, 50);
    return pool
      .filter((i) => i.name.toLowerCase().includes(needle) || i.code.toLowerCase().includes(needle))
      .slice(0, 50);
  }, [items, query, value]);

  useEffect(() => {
    optionRefs.current[activeIndex]?.scrollIntoView({ block: "nearest" });
  }, [activeIndex]);

  useEffect(() => {
    if (!open) return;
    function onDocClick(e) {
      if (rootRef.current && !rootRef.current.contains(e.target)) setOpen(false);
    }
    document.addEventListener("mousedown", onDocClick);
    return () => document.removeEventListener("mousedown", onDocClick);
  }, [open]);

  function optionId(index) {
    return `${listboxId}-opt-${index}`;
  }

  function pick(code) {
    onChange(code);
    setQuery("");
    setOpen(false);
    setActiveIndex(-1);
  }

  function handleKeyDown(e) {
    if (e.key === "ArrowDown") {
      e.preventDefault();
      if (!open) {
        setOpen(true);
        return;
      }
      setActiveIndex((i) => (suggestions.length ? (i + 1) % suggestions.length : -1));
    } else if (e.key === "ArrowUp") {
      e.preventDefault();
      setActiveIndex((i) => (i <= 0 ? suggestions.length - 1 : i - 1));
    } else if (e.key === "Enter") {
      // При отворен списък Enter само избира; при затворен изпраща формата (филтрите за търсене).
      if (open) {
        e.preventDefault();
        if (activeIndex >= 0 && activeIndex < suggestions.length) pick(suggestions[activeIndex].code);
      }
    } else if (e.key === "Escape") {
      if (open) {
        e.preventDefault();
        setOpen(false);
        setQuery("");
        setActiveIndex(-1);
      }
    }
  }

  return (
    <div className="nomenclature-combobox" ref={rootRef}>
      <input
        type="text"
        role="combobox"
        aria-expanded={open}
        aria-controls={listboxId}
        aria-autocomplete="list"
        aria-activedescendant={open && activeIndex >= 0 ? optionId(activeIndex) : undefined}
        title={!open && selected ? selected.name : undefined}
        value={inputValue}
        onChange={(e) => {
          setQuery(e.target.value);
          setOpen(true);
          setActiveIndex(-1);
        }}
        onFocus={(e) => {
          setOpen(true);
          setQuery(selected?.name || "");
          e.target.select();
        }}
        onKeyDown={handleKeyDown}
        placeholder={loading ? "Зареждане…" : placeholder}
        disabled={loading}
        autoComplete="off"
      />
      {value && !loading && (
        <button
          type="button"
          className="combobox-clear"
          onClick={() => pick("")}
          aria-label="Изчисти избора"
        >
          ×
        </button>
      )}
      {open && suggestions.length > 0 && (
        <ul className="suggestion-list" role="listbox" id={listboxId}>
          {suggestions.map((item, index) => (
            <li
              key={item.code}
              id={optionId(index)}
              role="option"
              aria-selected={index === activeIndex}
              className={index === activeIndex ? "active" : undefined}
              ref={(el) => {
                optionRefs.current[index] = el;
              }}
              onMouseDown={(e) => {
                e.preventDefault();
                pick(item.code);
              }}
              onMouseEnter={() => setActiveIndex(index)}
            >
              {item.name} <span className="code">({item.code})</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
