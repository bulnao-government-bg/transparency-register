import { useEffect, useId, useRef, useState } from "react";
import { easepick, LockPlugin, AmpPlugin } from "@easepick/bundle";
import "@easepick/bundle/dist/index.css";
// Easepick рендира календара в shadow DOM — обикновеният CSS import по-горе стилизира
// само светлия DOM (глобален stylesheet), НЕ прониква в shadow root-а. Затова трябва да
// подадем и resolved URL на стиловете през `css` опцията: `handleCSS()` (@easepick/core)
// маха `wrapper.style.display:"none"` едва след като зареди поне един URL от масива —
// с празен масив (`css: []`, старата стойност тук) `forEach` никога не изпълнява callback-а
// и wrapper-ът остава невидим ЗАВИНАГИ, независимо от клик/фокус/show() логиката. Точно
// затова падащият календар не отваряше никъде.
import easepickCssUrl from "@easepick/bundle/dist/index.css?url";

function isoToDisplay(iso) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso || "");
  if (!match) return "";
  const [, y, m, d] = match;
  return `${d}-${m}-${y}`;
}

function maskDateInput(raw) {
  const digits = raw.replace(/\D/g, "").slice(0, 8);
  const d = digits.slice(0, 2);
  const m = digits.slice(2, 4);
  const y = digits.slice(4, 8);
  let result = d;
  if (m) result += "-" + m;
  if (y) result += "-" + y;
  return result;
}

function displayToIso(display) {
  const match = /^(\d{2})-(\d{2})-(\d{4})$/.exec(display);
  if (!match) return null;
  const [, d, m, y] = match;
  const day = Number(d);
  const month = Number(m);
  const year = Number(y);
  const date = new Date(Date.UTC(year, month - 1, day));
  if (date.getUTCFullYear() !== year || date.getUTCMonth() !== month - 1 || date.getUTCDate() !== day) {
    return null;
  }
  return `${y}-${m}-${d}`;
}

/**
 * Дата във формат ДД-ММ-ГГГГ, единен за системата — value/onChange работят с ISO
 * ("YYYY-MM-DD"), за да не се налагат промени в извикващия код/бекенда.
 *
 * Два начина за въвеждане, синхронизирани към същата ISO стойност:
 * 1) маскиран текстов вход (директно писане) — {@code maxIso} тук е само UX подсказка
 *    "не по-късно от", бекендът пак валидира финално (същия принцип като
 *    utils/actIdentifierMask.js);
 * 2) Easepick calendar dropdown (readonly помощно поле) — избран заради лиценз на потребителя
 *    вместо нативен {@code <input type="date">}: нативният picker показва датата по
 *    locale-а на браузъра/OS (напр. mm/dd/yyyy на англоезичен браузър), без начин да се
 *    override-не от страницата; Easepick напротив взима {@code format}/{@code lang} директно
 *    от конфигурацията тук — гарантирано ДД-ММ-ГГГГ и български имена на месеци/дни навсякъде.
 */
export default function DateInput({ value, onChange, maxIso, required, id, disabled }) {
  const [text, setText] = useState(() => isoToDisplay(value));
  const errorId = useId();
  const calendarInputRef = useRef(null);
  const pickerRef = useRef(null);
  const onChangeRef = useRef(onChange);
  onChangeRef.current = onChange;

  // Стойността, подадена от самото писане: тя не презаписва написаното (напр. "" за недовършена дата).
  const typedRef = useRef(null);
  useEffect(() => {
    if (value !== typedRef.current) setText(isoToDisplay(value));
    typedRef.current = null;
  }, [value]);

  useEffect(() => {
    const picker = new easepick.create({
      element: calendarInputRef.current,
      css: [easepickCssUrl],
      format: "DD-MM-YYYY",
      lang: "bg",
      autoApply: true,
      zIndex: 4000,
      // AmpPlugin добавя падащи менюта за месец и година в хедъра — без тях датите
      // далеч в миналото (напр. дата на раждане на чужденец) се стигат само със
      // стрелка "предходен месец" един по един.
      plugins: maxIso ? [AmpPlugin, LockPlugin] : [AmpPlugin],
      AmpPlugin: {
        dropdown: { minYear: 1900, maxYear: new Date().getFullYear() + 1, months: true, years: true },
        darkMode: false,
      },
      LockPlugin: maxIso ? { maxDate: maxIso } : undefined,
      setup(p) {
        p.on("select", (e) => {
          onChangeRef.current(e.detail.date.format("YYYY-MM-DD"));
        });
      },
    });
    pickerRef.current = picker;
    return () => picker.destroy();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (!pickerRef.current) return;
    if (value) {
      pickerRef.current.setDate(value);
    } else {
      pickerRef.current.clear();
    }
  }, [value]);

  function handleChange(e) {
    const masked = maskDateInput(e.target.value);
    setText(masked);
    // Недовършена или невъзможна дата изчиства стойността — никога не остава предишната.
    const next = displayToIso(masked) ?? "";
    typedRef.current = next;
    onChange(next);
  }

  const iso = displayToIso(text);
  const invalidFormat = text.length === 10 && !iso;
  const tooLate = iso && maxIso && iso > maxIso;
  // Формулярът не се изпраща, докато в полето стои нещо, което не е приета дата.
  const textInputRef = useRef(null);
  const problem = text && !iso ? "Въведете датата като ДД-ММ-ГГГГ." : tooLate ? "Датата не може да бъде в бъдещето." : "";
  // value: изборът от календара не праща input/change и не чисти грешката от bgValidation.js; text: писането я чисти.
  useEffect(() => textInputRef.current.setCustomValidity(problem), [problem, value, text]);

  return (
    <>
      {/* Едно визуално поле: маскиран текст + компактен бутон-икона за Easepick — преди
          UX прегледа тук имаше две пълноразмерни текстови полета едно до друго
          ("ДД-ММ-ГГГГ" + отделно "Календар"), объркващо кое реално се записва.
          Easepick анкорът остава истински <input readOnly> (проверено работещо
          свързване, виж PROJECT_STATUS.md), но е визуално смален и текстово скрит —
          иконата отгоре е чисто декоративна (pointer-events:none), кликът минава към input-а. */}
      <div className="date-field">
        <input
          ref={textInputRef}
          id={id}
          type="text"
          inputMode="numeric"
          placeholder="ДД-ММ-ГГГГ"
          pattern="\d{2}-\d{2}-\d{4}"
          autoComplete="off"
          value={text}
          onChange={handleChange}
          required={required}
          maxLength={10}
          disabled={disabled}
          aria-describedby={invalidFormat || tooLate ? errorId : undefined}
        />
        <span className="date-field-trigger">
          <input ref={calendarInputRef} type="text" readOnly disabled={disabled} aria-label="Избери от календар" tabIndex={-1} />
          <span className="date-field-trigger-icon" aria-hidden="true">
            📅
          </span>
        </span>
      </div>
      {invalidFormat && (
        <span id={errorId} className="lookup-hint lookup-hint-warn" role="alert" aria-live="polite">
          Невалидна дата.
        </span>
      )}
      {tooLate && (
        <span id={errorId} className="lookup-hint lookup-hint-warn" role="alert" aria-live="polite">
          Датата не може да бъде в бъдещето.
        </span>
      )}
    </>
  );
}
