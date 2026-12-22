import { copyText } from "../utils/copyText";
import { useEffect, useRef, useState } from "react";
import FormError from "../components/FormError";
import { contentPages } from "../api/contentPages";
import { renderMarkdown } from "../utils/markdown";
import { formatDate } from "../utils/dateFormat";
import { fileToBase64 } from "../utils/fileToBase64";
import ConfirmModal from "../components/ConfirmModal";

const MAX_BYTES = 15 * 1024 * 1024;

// Разширение → MIME, за случаите когато браузърът не подаде file.type (напр. .odt/.ods).
const EXT_CONTENT_TYPE = {
  pdf: "application/pdf",
  docx: "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
  xlsx: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
  odt: "application/vnd.oasis.opendocument.text",
  ods: "application/vnd.oasis.opendocument.spreadsheet",
};

function formatBytes(n) {
  if (n < 1024) return `${n} B`;
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(0)} KB`;
  return `${(n / 1024 / 1024).toFixed(1)} MB`;
}

/**
 * Редакция на публичните информационни страници (Политика за достъпност,
 * Нормативна уредба, ЧЗВ и т.н.). Наборът е фиксиран — избираш страница отляво,
 * редактираш заглавие и съдържание (Markdown) с преглед в реално време.
 */
export default function ContentPagesPage() {
  const [pages, setPages] = useState([]);
  const [listError, setListError] = useState(null);
  const [selectedSlug, setSelectedSlug] = useState(null);

  const [title, setTitle] = useState("");
  const [body, setBody] = useState("");
  const [meta, setMeta] = useState(null); // { updatedAt, updatedBy }
  const [dirty, setDirty] = useState(false);
  const [error, setError] = useState(null);
  const [notice, setNotice] = useState(null);
  const [saving, setSaving] = useState(false);
  const [showPreview, setShowPreview] = useState(true);

  useEffect(() => {
    contentPages.list().then(setPages).catch((err) => setListError(err.message));
  }, []);

  useEffect(() => {
    if (!dirty) return;
    function onBeforeUnload(e) {
      e.preventDefault();
      e.returnValue = "";
    }
    window.addEventListener("beforeunload", onBeforeUnload);
    return () => window.removeEventListener("beforeunload", onBeforeUnload);
  }, [dirty]);

  async function selectPage(slug) {
    if (dirty && !window.confirm("Имате незаписани промени. Да ги отхвърля ли?")) return;
    setError(null);
    setNotice(null);
    try {
      const page = await contentPages.get(slug);
      setSelectedSlug(slug);
      setTitle(page.title);
      setBody(page.bodyMarkdown);
      setMeta({ updatedAt: page.updatedAt, updatedBy: page.updatedBy });
      setDirty(false);
    } catch (err) {
      setError(err.message);
    }
  }

  async function handleSave(e) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const saved = await contentPages.save(selectedSlug, { title, bodyMarkdown: body });
      setMeta({ updatedAt: saved.updatedAt, updatedBy: saved.updatedBy });
      setDirty(false);
      setNotice("Страницата е записана и е публикувана.");
      setPages((prev) => prev.map((p) => (p.slug === selectedSlug ? { ...p, title: saved.title } : p)));
    } catch (err) {
      setError(err.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <section>
      <h1>Информационни страници</h1>
      <p className="lead">
        Публичните страници (Политики, Нормативна уредба, ЧЗВ, Указания и др.). Записването
        публикува промяната веднага.
      </p>

      {listError && (
        <FormError>
          {listError}
        </FormError>
      )}

      <div className="content-pages-layout">
        <nav className="content-pages-list" aria-label="Страници">
          {pages.map((p) => (
            <button
              key={p.slug}
              type="button"
              className={"content-pages-list-item" + (p.slug === selectedSlug ? " active" : "")}
              onClick={() => selectPage(p.slug)}
            >
              <span className="content-pages-list-title">{p.title}</span>
              <span className="content-pages-list-slug">/{p.slug}</span>
            </button>
          ))}
        </nav>

        <div className="content-pages-editor">
          {!selectedSlug && <p className="notice">Изберете страница отляво, за да я редактирате.</p>}

          {selectedSlug && (
            <form className="stacked-form" onSubmit={handleSave}>
              {meta && (
                <p className="notice">
                  Последна редакция: {formatDate(meta.updatedAt)} · {meta.updatedBy}
                </p>
              )}
              {error && (
                <FormError>
                  {error}
                </FormError>
              )}
              {notice && (
                <p className="notice" role="status" aria-live="polite">
                  {notice}
                </p>
              )}

              <label>
                Заглавие
                <input
                  value={title}
                  onChange={(e) => {
                    setDirty(true);
                    setTitle(e.target.value);
                  }}
                  required
                />
              </label>

              <label className="content-pages-body-label">
                Съдържание (Markdown)
                <label className="content-pages-preview-toggle">
                  <input
                    type="checkbox"
                    checked={showPreview}
                    onChange={(e) => setShowPreview(e.target.checked)}
                  />
                  Преглед
                </label>
              </label>

              <div className={"content-pages-body" + (showPreview ? " with-preview" : "")}>
                <textarea
                  rows={22}
                  value={body}
                  onChange={(e) => {
                    setDirty(true);
                    setBody(e.target.value);
                  }}
                  required
                />
                {showPreview && (
                  <div
                    className="content-pages-preview content-body"
                    // eslint-disable-next-line react/no-danger
                    dangerouslySetInnerHTML={{ __html: renderMarkdown(body) }}
                  />
                )}
              </div>

              <button type="submit" disabled={saving || !dirty}>
                {saving ? "Записване…" : "Запиши и публикувай"}
              </button>
            </form>
          )}

          {selectedSlug && <AttachmentsPanel slug={selectedSlug} />}
        </div>
      </div>
    </section>
  );
}

/**
 * Прикачени файлове за страницата (линкове за сваляне). Администраторът качва файл,
 * копира Markdown фрагмента и го вмъква в тялото на страницата, където иска връзката.
 * Няма авто-секция „Приложени документи" — линкът се появява само там, където е вмъкнат.
 */
function AttachmentsPanel({ slug }) {
  const [items, setItems] = useState([]);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const [copiedId, setCopiedId] = useState(null);
  const [deleteId, setDeleteId] = useState(null);
  const fileRef = useRef(null);

  useEffect(() => {
    setError(null);
    contentPages.listAttachments(slug).then(setItems).catch((err) => setError(err.message));
  }, [slug]);

  async function handleUpload(e) {
    const file = e.target.files?.[0];
    if (!file) return;
    const ext = file.name.split(".").pop()?.toLowerCase();
    const contentType = file.type || EXT_CONTENT_TYPE[ext] || "";
    if (!Object.values(EXT_CONTENT_TYPE).includes(contentType)) {
      setError("Недопустим формат. Позволени са PDF, DOCX, XLSX, ODT, ODS.");
      if (fileRef.current) fileRef.current.value = "";
      return;
    }
    if (file.size > MAX_BYTES) {
      setError("Файлът надвишава 15 MB.");
      if (fileRef.current) fileRef.current.value = "";
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const dataBase64 = await fileToBase64(file);
      const added = await contentPages.addAttachment(slug, { fileName: file.name, contentType, dataBase64 });
      setItems((prev) => [...prev, added]);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
      if (fileRef.current) fileRef.current.value = "";
    }
  }

  async function handleDelete(id) {
    setDeleteId(null);
    setBusy(true);
    setError(null);
    try {
      await contentPages.deleteAttachment(slug, id);
      setItems((prev) => prev.filter((a) => a.id !== id));
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  function snippetFor(a) {
    return `[${a.fileName}](/api/v1/public/content-pages/${slug}/attachments/${a.id})`;
  }

  async function copySnippet(a) {
    if (await copyText(snippetFor(a))) {
      setCopiedId(a.id);
      setTimeout(() => setCopiedId((c) => (c === a.id ? null : c)), 1500);
    } else {
      setError("Копирането не бе разрешено от браузъра — маркирайте и копирайте фрагмента ръчно.");
    }
  }

  return (
    <div className="attachments-panel">
      <h2>Прикачени файлове</h2>
      <p className="muted">
        Качете файл и вмъкнете копирания Markdown фрагмент в тялото на страницата там, където
        искате връзката за сваляне. Позволени: PDF, DOCX, XLSX, ODT, ODS. Максимум 15 MB.
      </p>

      {error && (
        <FormError>
          {error}
        </FormError>
      )}

      <label className="button-link" style={{ cursor: busy ? "wait" : "pointer" }}>
        {busy ? "Качване…" : "Качи файл"}
        <input
          ref={fileRef}
          type="file"
          accept=".pdf,.docx,.xlsx,.odt,.ods"
          onChange={handleUpload}
          disabled={busy}
          style={{ display: "none" }}
        />
      </label>

      {items.length === 0 ? (
        <p className="muted">Няма прикачени файлове.</p>
      ) : (
        <table className="results-table">
          <thead>
            <tr>
              <th>Файл</th>
              <th>Размер</th>
              <th>Качен</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {items.map((a) => (
              <tr key={a.id}>
                <td>
                  <code>{snippetFor(a)}</code>
                </td>
                <td>{formatBytes(a.byteSize)}</td>
                <td>{formatDate(a.uploadedAt)}</td>
                <td className="row-actions">
                  <button type="button" className="link-button" onClick={() => copySnippet(a)}>
                    {copiedId === a.id ? "Копирано ✓" : "Копирай фрагмент"}
                  </button>
                  <button type="button" className="link-button" onClick={() => setDeleteId(a.id)} disabled={busy}>
                    Изтрий
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <ConfirmModal
        open={Boolean(deleteId)}
        title="Изтриване на файл"
        message="Да изтрия ли този файл? Всички връзки към него в текста на страницата ще спрат да работят. Действието е необратимо."
        confirmLabel="Изтрий файла"
        danger
        busy={busy}
        onCancel={() => setDeleteId(null)}
        onConfirm={() => handleDelete(deleteId)}
      />
    </div>
  );
}
