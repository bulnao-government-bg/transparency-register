import { useEffect, useId, useMemo, useRef, useState } from "react";
import { useNomenclature } from "../hooks/useNomenclature";

/**
 * Многозначен избор от номенклатура (М11) — търсене по име/код + добавяне
 * като "чипове". Ползва се за POLICYAREAS/AREAOFINTEREST при вписване (spec:
 * cardinality 1..*, а AREAOFINTEREST има 300+ стойности — обикновен
 * многоредов <select multiple> е неизползваем UX за такъв обем).
 *
 * ARIA combobox модел (WAI-ARIA APG "Combobox with List Autocomplete") — фокусът
 * остава в текстовото поле, стрелките/Enter/Escape управляват предложенията през
 * aria-activedescendant, вместо всяко предложение да е отделно табируемо.
 * Списъкът се отваря още на фокус (подреден по код, с превъртане) — като
 * NomenclatureCombobox в /calendar — и остава отворен след добавяне.
 *
 * {@code id} е за {@code htmlFor} на обграждащия label: без него щракване върху надписа
 * задейства първия бутон вътре — „×" на първата избрана стойност.
 */
export default function NomenclatureMultiSelect({ id, type, values, onChange }) {
  const { items, loading } = useNomenclature(type);
  const [query, setQuery] = useState("");
  const [open, setOpen] = useState(false);
  const [activeIndex, setActiveIndex] = useState(-1);
  const listboxId = useId();
  const rootRef = useRef(null);
  const optionRefs = useRef([]);

  const selectedItems = useMemo(
    () => values.map((code) => items.find((i) => i.code === code)).filter(Boolean),
    [values, items],
  );

  const suggestions = useMemo(() => {
    if (!open) return [];
    const needle = query.trim().toLowerCase();
    return items
      .filter((i) => !values.includes(i.code))
      .filter((i) => !needle || i.name.toLowerCase().includes(needle) || i.code.toLowerCase().includes(needle));
  }, [items, query, values, open]);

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

  function add(code) {
    onChange([...values, code]);
    setQuery("");
    setActiveIndex(-1);
  }

  function remove(code) {
    onChange(values.filter((c) => c !== code));
  }

  function handleQueryChange(e) {
    setQuery(e.target.value);
    setOpen(true);
    setActiveIndex(-1);
  }

  function handleKeyDown(e) {
    if (e.key === "ArrowDown" && !open) {
      e.preventDefault();
      setOpen(true);
      return;
    }
    if (e.key === "Escape" && open) {
      e.preventDefault();
      setOpen(false);
      setQuery("");
      setActiveIndex(-1);
      return;
    }
    if (e.key === "Tab") setOpen(false);
    if (e.key === "Enter") {
      e.preventDefault(); // Enter само избира — никога не изпраща формата.
      if (activeIndex >= 0 && activeIndex < suggestions.length) add(suggestions[activeIndex].code);
      return;
    }
    if (suggestions.length === 0) return;
    if (e.key === "ArrowDown") {
      e.preventDefault();
      setActiveIndex((i) => (i + 1) % suggestions.length);
    } else if (e.key === "ArrowUp") {
      e.preventDefault();
      setActiveIndex((i) => (i <= 0 ? suggestions.length - 1 : i - 1));
    }
  }

  return (
    <div className="nomenclature-multiselect" ref={rootRef}>
      {selectedItems.length > 0 && (
        <ul className="chip-list">
          {selectedItems.map((item) => (
            <li key={item.code} className="chip">
              {item.name}
              <button type="button" onClick={() => remove(item.code)} aria-label={`Премахни ${item.name}`}>
                ×
              </button>
            </li>
          ))}
        </ul>
      )}
      <input
        id={id}
        type="text"
        role="combobox"
        aria-expanded={suggestions.length > 0}
        aria-controls={listboxId}
        aria-autocomplete="list"
        aria-activedescendant={activeIndex >= 0 ? optionId(activeIndex) : undefined}
        value={query}
        onChange={handleQueryChange}
        onFocus={() => setOpen(true)}
        onClick={() => setOpen(true)}
        onKeyDown={handleKeyDown}
        placeholder={loading ? "Зареждане…" : "Изберете от списъка или търсете по име/код…"}
        disabled={loading}
        autoComplete="off"
      />
      {suggestions.length > 0 && (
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
              // mousedown вместо click + preventDefault, за да не губи фокус input-ът
              // преди избора (стандартна практика за ARIA combobox).
              onMouseDown={(e) => {
                e.preventDefault();
                add(item.code);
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
