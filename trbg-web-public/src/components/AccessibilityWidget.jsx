import { useEffect } from "react";

/**
 * Инициализира приставката „Меню за достъпност" на Информационно обслужване АД
 * (вендорнат скрипт под public/assets/accessibility/, MIT — от github.com/midt-bg/sigma).
 * Приставката инжектира плаващ бутон в <body> и работи извън React дървото; този
 * компонент само я стартира, след като скриптът се зареди, и инсталира резервни
 * стилове за „текстовата версия" (SPA пре-рендер може да изтрие инжектираните от
 * приставката стилове). Пренесено от SIGMA AccessibilityWidget.tsx.
 */

const TOOLBAR_SELECTOR = ".accessibility-controls.a11y-tools";
const SURVIVAL_STYLE_ID = "a11y-survival";
const INIT_TIMEOUT_MS = 10_000;
const POLL_INTERVAL_MS = 100;

const SURVIVAL_CSS = `
@font-face{font-family:'adys';src:url(/assets/accessibility/ADYS-Regular-V5-4.ttf);font-weight:normal;font-style:normal}
html.a11y-textonly .skip-link:not(:focus){position:absolute!important;left:-9999px!important;top:-9999px!important;width:1px!important;height:1px!important;overflow:hidden!important}
html.a11y-textonly img,html.a11y-textonly svg,html.a11y-textonly video{display:none!important}
html.a11y-textonly .a11y-tools__button{display:none!important}
html.a11y-textonly :focus-visible{outline:3px solid #0a58ca!important;outline-offset:2px!important}
html.a11y-textonly .accessibility-controls.a11y-tools{display:block!important;position:static!important;border:2px solid #0a58ca!important;background:#eef4ff!important;color:#000!important;padding:8px!important;margin:0 0 12px!important;max-width:680px!important}
html.a11y-textonly .a11y-tools__nav{margin:0!important}
html.a11y-textonly .a11y-tools__title{font-weight:700!important;margin:4px 0!important}
html.a11y-textonly .a11y__item button,html.a11y-textonly .a11y__item__button,html.a11y-textonly .a11y-tools__contrast button{border:1px solid #333!important;background:#fff!important;color:#000!important;padding:4px 8px!important;margin:2px!important;cursor:pointer!important}
html.a11y-textonly body{max-width:1000px!important;margin:0 auto!important;padding:16px!important;line-height:1.5!important}
html.a11y-textonly .a11y-tools__list{list-style:none!important;margin:0!important;padding:0!important}
html.a11y-textonly .a11y-tools__contrast{display:flex!important;flex-wrap:wrap!important;gap:6px!important;margin:4px 0 8px!important}
html.a11y-textonly .a11y__item{margin:4px 0!important}
html.a11y-textonly .app-header,html.a11y-textonly .site-footer{border-bottom:1px solid #bbb!important;padding-bottom:10px!important;margin-bottom:16px!important}
html.a11y-textonly.font-resize,html.a11y-textonly .font-resize{font-size:200%!important}
@media(min-width:48em){html.a11y-textonly.font-resize,html.a11y-textonly .font-resize{font-size:120%!important}}
@media(min-width:75em){html.a11y-textonly.font-resize,html.a11y-textonly .font-resize{font-size:135%!important}}
html.a11y-textonly.dyslectic-font,html.a11y-textonly.dyslectic-font *{font-family:'adys'!important}
`;

let accessibilityStarted = false;
let survivalStyleSheet;

function getAccessibilityInitializer() {
  if (typeof window.accessibility === "function") {
    return window.accessibility;
  }
  return undefined;
}

function installAccessibilitySurvivalStyles() {
  if (
    "adoptedStyleSheets" in document &&
    typeof CSSStyleSheet === "function" &&
    "replaceSync" in CSSStyleSheet.prototype
  ) {
    if (!survivalStyleSheet) {
      survivalStyleSheet = new CSSStyleSheet();
      survivalStyleSheet.replaceSync(SURVIVAL_CSS);
    }
    if (!document.adoptedStyleSheets.includes(survivalStyleSheet)) {
      document.adoptedStyleSheets = [...document.adoptedStyleSheets, survivalStyleSheet];
    }
    return;
  }

  let style = document.getElementById(SURVIVAL_STYLE_ID);
  if (!style) {
    style = document.createElement("style");
    style.id = SURVIVAL_STYLE_ID;
    style.textContent = SURVIVAL_CSS;
    document.head.appendChild(style);
  }
}

function activateTextOnlyMarker() {
  document.documentElement.classList.add("a11y-textonly");
  installAccessibilitySurvivalStyles();
}

function deactivateTextOnlyMarker() {
  document.documentElement.classList.remove("a11y-textonly");
}

export default function AccessibilityWidget() {
  useEffect(() => {
    let stopped = false;
    let intervalId;
    const startedAt = Date.now();

    function stop() {
      stopped = true;
      if (intervalId !== undefined) {
        window.clearInterval(intervalId);
      }
      window.removeEventListener("load", tryInitialize);
    }

    function tryInitialize() {
      if (stopped) return true;
      if (accessibilityStarted || document.querySelector(TOOLBAR_SELECTOR)) {
        stop();
        return true;
      }
      const initialize = getAccessibilityInitializer();
      if (!initialize) {
        if (Date.now() - startedAt >= INIT_TIMEOUT_MS) {
          stop();
          return true;
        }
        return false;
      }

      accessibilityStarted = true;
      installAccessibilitySurvivalStyles();
      Promise.resolve(
        initialize({
          parentSelector: "body",
          navSelector: "nav",
          mainSelector: "#main-content",
          lng: "bg",
          hideSelectors: ["img", "video", "svg"],
          textVersionOnCallbacks: [activateTextOnlyMarker],
          textVersionOffCallbacks: [deactivateTextOnlyMarker],
        })
      ).catch(() => undefined);
      stop();
      return true;
    }

    window.addEventListener("load", tryInitialize);
    tryInitialize();
    if (!stopped) {
      intervalId = window.setInterval(tryInitialize, POLL_INTERVAL_MS);
    }

    return stop;
  }, []);

  return null;
}
