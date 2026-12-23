import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import ConfirmModal from "../components/ConfirmModal";
import StatusBadge from "../components/StatusBadge";
import { usePageHeader } from "../components/PageHeaderContext";
import { partnerClient } from "../api/partnerClient";
import { formatDate } from "../utils/dateFormat";

/**
 * Управление на партньорския API клиент (OAuth2 client-credentials) на институцията
 * по чл. 5 — за да може информационната ѝ система да протоколира срещи (чл. 10) и
 * да ги обвързва с проекти на актове (чл. 11) машина-към-машина. Виж docs/partner-api.md.
 * Точно един клиент на институция. client_secret се показва само веднъж.
 */
export default function PartnerClientPage() {
  usePageHeader(
    "Партньорски достъп (API)",
    "Достъп на информационната система на институцията до протоколиране на срещи"
  );

  const [client, setClient] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const [issued, setIssued] = useState(null); // { clientId, clientSecret } — показва се веднъж
  const [confirm, setConfirm] = useState(null); // "rotate" | "deactivate" | null

  function refresh() {
    setLoading(true);
    partnerClient
      .current()
      .then(setClient)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }

  useEffect(refresh, []);

  async function run(action) {
    setBusy(true);
    setError(null);
    try {
      return await action();
    } catch (err) {
      setError(err.message);
      return null;
    } finally {
      setBusy(false);
    }
  }

  async function handleCreate() {
    const result = await run(partnerClient.create);
    if (result) {
      setIssued(result);
      refresh();
    }
  }

  async function handleRotate() {
    setConfirm(null);
    const result = await run(partnerClient.rotateSecret);
    if (result) {
      setIssued(result);
      refresh();
    }
  }

  async function handleToggleActive() {
    setConfirm(null);
    const result = await run(client?.active ? partnerClient.deactivate : partnerClient.activate);
    if (result) refresh();
  }

  return (
    <section>
      <p className="lead">
        Ако Вашият орган по чл. 5 поддържа собствена информационна система, тук създавате един API
        клиент, с който тя протоколира срещи и ги обвързва с проекти на актове, без ръчно въвеждане
        през този портал. Техническо описание: документа „Указания" и{" "}
        <code>docs/partner-api.md</code> в хранилището.
      </p>

      {error && <FormError>{error}</FormError>}

      {issued && (
        <div className="card notice" style={{ borderLeft: "4px solid var(--color-primary)" }}>
          <h2>Запишете тайната сега</h2>
          <p>
            <strong>client_secret</strong> се показва <strong>само този път</strong>. Съхранете го
            сигурно в конфигурацията на Вашата система. Ако го изгубите — използвайте „Ротирай
            тайната", за да генерирате нов.
          </p>
          <dl className="detail-list">
            <dt>client_id</dt>
            <dd className="mono">{issued.clientId}</dd>
            <dt>client_secret</dt>
            <dd className="mono">{issued.clientSecret}</dd>
          </dl>
          <button type="button" onClick={() => setIssued(null)}>
            Записах я
          </button>
        </div>
      )}

      {loading ? (
        <p>Зареждане…</p>
      ) : client ? (
        <div className="detail-card">
          <h2>Текущ клиент</h2>
          <dl className="detail-list">
            <dt>client_id</dt>
            <dd className="mono">{client.clientId}</dd>
            <dt>Състояние</dt>
            <dd>
              <StatusBadge
                label={client.active ? "Активен" : "Деактивиран"}
                tone={client.active ? "success" : "error"}
              />
            </dd>
            <dt>Създаден на</dt>
            <dd className="mono">{client.createdAt ? formatDate(client.createdAt) : "—"}</dd>
            <dt>Тайната сменена на</dt>
            <dd className="mono">
              {client.secretRotatedAt ? formatDate(client.secretRotatedAt) : "—"}
            </dd>
            <dt>Токен</dt>
            <dd className="mono">POST /api/v1/partner/token</dd>
          </dl>
          <div className="row-actions">
            <button type="button" disabled={busy} onClick={() => setConfirm("rotate")}>
              Ротирай тайната
            </button>
            <button
              type="button"
              className={client.active ? "button-danger" : ""}
              disabled={busy}
              onClick={() => setConfirm("deactivate")}
            >
              {client.active ? "Деактивирай" : "Активирай"}
            </button>
          </div>
        </div>
      ) : (
        <div className="card empty-state">
          <p>Вашата институция още няма партньорски API клиент.</p>
          <button type="button" disabled={busy} onClick={handleCreate}>
            Създай API клиент
          </button>
        </div>
      )}

      <ConfirmModal
        open={confirm === "rotate"}
        title="Ротиране на тайната"
        message="Старата тайна спира да важи веднага. Издадените токени работят до изтичането си (до 10 минути). Вашата система трябва да се преконфигурира с новата тайна."
        confirmLabel="Ротирай"
        danger
        busy={busy}
        onCancel={() => setConfirm(null)}
        onConfirm={handleRotate}
      />
      <ConfirmModal
        open={confirm === "deactivate"}
        title={client?.active ? "Деактивиране на клиента" : "Активиране на клиента"}
        message={
          client?.active
            ? "Информационната система на институцията ще спре да може да протоколира срещи през API. Ръчното въвеждане през портала остава."
            : "Клиентът ще може отново да получава токени със същата тайна. Ако достъпът е спрян от Сметната палата, старата тайна вече не важи — ротирайте я."
        }
        confirmLabel={client?.active ? "Деактивирай" : "Активирай"}
        danger={client?.active}
        busy={busy}
        onCancel={() => setConfirm(null)}
        onConfirm={handleToggleActive}
      />
    </section>
  );
}
