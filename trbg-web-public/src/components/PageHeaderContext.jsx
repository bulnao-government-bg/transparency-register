import { createContext, useContext, useEffect, useState } from "react";

const PageHeaderContext = createContext(null);

/** Държи текущото заглавие+подзаглавие на страницата — рендирано в topbar-а на служебния
 * shell (Layout.jsx), не вътре в съдържанието на всяка страница (UX преглед к1 — единен
 * header паттерн навсякъде, matching прототипа). */
export function PageHeaderProvider({ children }) {
  const [header, setHeader] = useState({ title: "", subtitle: "" });
  return <PageHeaderContext.Provider value={{ header, setHeader }}>{children}</PageHeaderContext.Provider>;
}

export function usePageHeaderContext() {
  const ctx = useContext(PageHeaderContext);
  if (!ctx) {
    throw new Error("usePageHeaderContext трябва да се ползва вътре в PageHeaderProvider.");
  }
  return ctx;
}

/** Извиква се от всяка /account/** страница, за да зададе заглавието на topbar-а. */
export function usePageHeader(title, subtitle) {
  const { setHeader } = usePageHeaderContext();
  useEffect(() => {
    setHeader({ title, subtitle: subtitle || "" });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [title, subtitle]);
}
