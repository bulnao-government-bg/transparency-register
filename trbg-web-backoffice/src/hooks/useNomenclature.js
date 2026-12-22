import { useEffect, useState } from "react";
import { nomenclatures } from "../api/nomenclatures";

/** Зарежда активните стойности на дадена номенклатура (М11) — публичен ендпойнт, без вход. */
export function useNomenclature(type) {
  const [items, setItems] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    nomenclatures
      .byType(type)
      .then((data) => {
        if (!cancelled) setItems(Array.isArray(data) ? data : []);
      })
      .catch(() => {
        if (!cancelled) setItems([]);
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [type]);

  return { items, loading };
}
