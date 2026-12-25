"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import Link from "next/link";

import {
  TEMPLATES,
  type TemplateId,
} from "../../lib/gallery-templates";
import type { GallerySummary } from "../../lib/gallery-types";

const fmtDate = (iso: string) =>
  new Date(iso).toLocaleDateString("en-IN", {
    day: "numeric",
    month: "short",
    year: "numeric",
  });

const templateName = (id: TemplateId) =>
  TEMPLATES.find((t) => t.id === id)?.name ?? "Studio";

const errText = (value: unknown) =>
  value instanceof Error ? value.message : "Something went wrong";

type FormState = {
  client: string;
  title: string;
  driveUrl: string;
  password: string;
  template: TemplateId;
  storage: "drive" | "r2";
};

const EMPTY_FORM: FormState = {
  client: "",
  title: "",
  driveUrl: "",
  password: "",
  template: "studio",
  storage: "drive",
};

type StorageConfig = { drive: boolean; r2: boolean };

export default function StudioGalleries() {
  const [storageConfig, setStorageConfig] = useState<StorageConfig>({
    drive: true,
    r2: true,
  });
  const [galleries, setGalleries] = useState<GallerySummary[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [busySlug, setBusySlug] = useState<string | null>(null);
  const [copied, setCopied] = useState<string | null>(null);

  const [form, setForm] = useState<FormState>(EMPTY_FORM);
  const [createBusy, setCreateBusy] = useState(false);
  const [createError, setCreateError] = useState("");

  const uploadInputRef = useRef<HTMLInputElement>(null);
  const [uploadSlug, setUploadSlug] = useState<string | null>(null);
  const [uploadBusy, setUploadBusy] = useState(false);

  const load = useCallback(async (token: string) => {
    setLoading(true);
    setError("");
    try {
      const res = await fetch("/api/gallery", {
        headers: { Authorization: `Bearer ${token}` },
      });
      const data = await res.json().catch(() => []);
      if (!res.ok) {
        throw new Error(
          typeof data?.detail === "string" ? data.detail : "Could not load galleries."
        );
      }
      setGalleries(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(errText(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const token = localStorage.getItem("slayo_token");
    if (token) void load(token);
    fetch("/api/gallery/config")
      .then((res) => (res.ok ? res.json() : null))
      .then((data: StorageConfig | null) => {
        if (!data) return;
        setStorageConfig(data);
        if (!data.drive && data.r2) {
          setForm((prev) => ({ ...prev, storage: "r2" }));
        }
      })
      .catch(() => undefined);
  }, [load]);

  const create = async (e: React.FormEvent) => {
    e.preventDefault();
    const token = localStorage.getItem("slayo_token");
    if (!token) return;
    setCreateBusy(true);
    setCreateError("");
    try {
      const res = await fetch("/api/gallery", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify(form),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(
          typeof data?.detail === "string" ? data.detail : "Could not create the gallery."
        );
      }
      setGalleries((prev) => [data as GallerySummary, ...prev]);
      setForm(EMPTY_FORM);
    } catch (err) {
      setCreateError(errText(err));
    } finally {
      setCreateBusy(false);
    }
  };

  const patch = async (slug: string, body: Record<string, unknown>) => {
    const token = localStorage.getItem("slayo_token");
    if (!token) return;
    setBusySlug(slug);
    setError("");
    try {
      const res = await fetch(`/api/gallery/${encodeURIComponent(slug)}`, {
        method: "PATCH",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify(body),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(
          typeof data?.detail === "string" ? data.detail : "Update failed."
        );
      }
      setGalleries((prev) =>
        prev.map((g) => (g.slug === slug ? { ...g, ...(data as GallerySummary) } : g))
      );
    } catch (err) {
      setError(errText(err));
    } finally {
      setBusySlug(null);
    }
  };

  const remove = async (gallery: GallerySummary) => {
    if (!confirm(`Delete "${gallery.client || gallery.title}"?`)) return;
    const token = localStorage.getItem("slayo_token");
    if (!token) return;
    setBusySlug(gallery.slug);
    setError("");
    try {
      const res = await fetch(`/api/gallery/${encodeURIComponent(gallery.slug)}`, {
        method: "DELETE",
        headers: { Authorization: `Bearer ${token}` },
      });
      if (!res.ok) {
        const data = await res.json().catch(() => ({}));
        throw new Error(
          typeof data?.detail === "string" ? data.detail : "Delete failed."
        );
      }
      setGalleries((prev) => prev.filter((x) => x.slug !== gallery.slug));
    } catch (err) {
      setError(errText(err));
    } finally {
      setBusySlug(null);
    }
  };

  const copy = async (gallery: GallerySummary) => {
    try {
      await navigator.clipboard.writeText(
        `${window.location.origin}${gallery.clientShareUrl}`
      );
      setCopied(gallery.slug);
      setTimeout(() => setCopied(null), 1500);
    } catch {
      // clipboard unavailable
    }
  };

  const openUpload = (slug: string) => {
    setUploadSlug(slug);
    requestAnimationFrame(() => uploadInputRef.current?.click());
  };

  const upload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const slug = uploadSlug;
    const files = e.target.files;
    if (!slug || !files || files.length === 0) return;
    const token = localStorage.getItem("slayo_token");
    if (!token) return;
    setUploadBusy(true);
    setError("");
    try {
      // Presign on the server, then PUT each file straight to R2 —
      // the bytes never pass through our server (no body-size limits).
      for (const file of Array.from(files)) {
        const res = await fetch(
          `/api/gallery/${encodeURIComponent(slug)}/photos/presign`,
          {
            method: "POST",
            headers: {
              "Content-Type": "application/json",
              Authorization: `Bearer ${token}`,
            },
            body: JSON.stringify({ filename: file.name, size: file.size }),
          }
        );
        const ticket = await res.json().catch(() => ({}));
        if (!res.ok || !ticket.uploadUrl) {
          throw new Error(
            typeof ticket?.detail === "string"
              ? ticket.detail
              : "Could not prepare the upload."
          );
        }
        const put = await fetch(ticket.uploadUrl, {
          method: "PUT",
          headers: ticket.contentType
            ? { "Content-Type": ticket.contentType }
            : undefined,
          body: file,
        });
        if (!put.ok) {
          throw new Error(`Cloudflare R2 rejected "${file.name}".`);
        }
      }

      const confirm = await fetch(
        `/api/gallery/${encodeURIComponent(slug)}/photos/confirm`,
        { method: "POST", headers: { Authorization: `Bearer ${token}` } }
      );
      const data = await confirm.json().catch(() => ({}));
      if (!confirm.ok) {
        throw new Error(
          typeof data?.detail === "string" ? data.detail : "Upload failed."
        );
      }
      const count = Array.isArray(data?.photos) ? data.photos.length : null;
      setGalleries((prev) =>
        prev.map((g) =>
          g.slug === slug && count !== null ? { ...g, photoCount: count } : g
        )
      );
    } catch (err) {
      setError(errText(err));
    } finally {
      setUploadBusy(false);
      setUploadSlug(null);
      if (uploadInputRef.current) uploadInputRef.current.value = "";
    }
  };

  return (
    <>
      <div className="studio-top">
        <div>
          <div className="kicker">GALLERIES</div>
          <h1 className="page-h1">Deliver galleries.</h1>
          <p className="sub" style={{ margin: 0 }}>
            Create a private, link-only gallery for your client — from a shared
            Google Drive folder or by uploading photos.
          </p>
        </div>
      </div>

      <>
          <form className="card gallery-form" onSubmit={create}>
            <div className="span-3">
              <span className="flabel">Photo source</span>
              <div style={{ display: "flex", gap: 10, flexWrap: "wrap" }}>
                <button
                  type="button"
                  className={`tag tag-btn ${form.storage === "drive" ? "on" : ""}`}
                  onClick={() => setForm({ ...form, storage: "drive" })}
                >
                  Google Drive folder
                </button>
                <button
                  type="button"
                  className={`tag tag-btn ${form.storage === "r2" ? "on" : ""}`}
                  onClick={() => setForm({ ...form, storage: "r2" })}
                  disabled={!storageConfig.r2}
                >
                  R2 upload
                </button>
              </div>
            </div>
            <div className="fgroup">
              <label className="flabel" htmlFor="g-client">
                Client name
              </label>
              <input
                id="g-client"
                className="field"
                value={form.client}
                onChange={(e) => setForm({ ...form, client: e.target.value })}
                placeholder="e.g. The Martins"
              />
            </div>
            <div className="fgroup">
              <label className="flabel" htmlFor="g-title">
                Gallery title
              </label>
              <input
                id="g-title"
                className="field"
                value={form.title}
                onChange={(e) => setForm({ ...form, title: e.target.value })}
                placeholder="e.g. Family session, June"
              />
            </div>
            <div className="fgroup">
              <label className="flabel" htmlFor="g-code">
                Access code (optional)
              </label>
              <input
                id="g-code"
                className="field"
                value={form.password}
                onChange={(e) => setForm({ ...form, password: e.target.value })}
                placeholder="Gate behind a code"
              />
            </div>

            <div className="span-3">
              <span className="flabel">Template</span>
              <div className="gallery-templates" style={{ marginTop: 8 }}>
                {TEMPLATES.map((template) => {
                  const [bg, accent] = template.swatch;
                  const active = form.template === template.id;
                  return (
                    <button
                      type="button"
                      key={template.id}
                      onClick={() => setForm({ ...form, template: template.id })}
                      className={`gallery-template${active ? " on" : ""}`}
                    >
                      <span className="swatch" style={{ background: bg }}>
                        <i style={{ background: accent }} />
                      </span>
                      <span className="name">{template.name}</span>
                      <span className="blurb">{template.blurb}</span>
                    </button>
                  );
                })}
              </div>
            </div>

            {form.storage === "drive" ? (
              <div className="span-3">
                <label className="flabel" htmlFor="g-drive">
                  Google Drive folder link
                </label>
                <input
                  id="g-drive"
                  className="field"
                  value={form.driveUrl}
                  onChange={(e) => setForm({ ...form, driveUrl: e.target.value })}
                  placeholder="https://drive.google.com/drive/folders/…"
                />
                <p className="gallery-hint">
                  Share the folder as “Anyone with the link” (Viewer). Image
                  files are published automatically — no API key needed.
                </p>
              </div>
            ) : (
              <div className="span-3">
                <p className="gallery-hint">
                  R2-backed gallery: create it first, then use{" "}
                  <strong>Add photos</strong> on the gallery row to upload
                  images (up to 25 MB each).
                </p>
              </div>
            )}

            <div className="span-3" style={{ display: "flex", gap: 14, alignItems: "center", flexWrap: "wrap" }}>
              <button
                className="btn btn-primary"
                disabled={
                  createBusy ||
                  (form.storage === "drive" && !form.driveUrl.trim())
                }
              >
                {createBusy ? "Connecting…" : "Create gallery"}
              </button>
              {createError && (
                <p className="admin-err" style={{ margin: 0 }}>
                  {createError}
                </p>
              )}
            </div>
          </form>

          <input
            ref={uploadInputRef}
            type="file"
            accept="image/*"
            multiple
            hidden
            onChange={upload}
          />

          <div className="card gallery-list">
            <div className="gallery-list-head">
              <div className="kicker" style={{ margin: 0 }}>
                GALLERIES
              </div>
              {loading && (
                <span className="sub" style={{ margin: 0, fontSize: 13 }}>
                  Loading…
                </span>
              )}
            </div>

            {error && (
              <p className="admin-err" style={{ margin: "12px 18px" }}>
                {error}
              </p>
            )}

            {galleries.length === 0 && !loading && (
              <p className="sub" style={{ margin: 0, padding: "18px" }}>
                Nothing yet — add your first gallery above.
              </p>
            )}

            {galleries.map((gallery) => (
              <div className="gallery-row" key={gallery.slug}>
                <div>
                  <div className="g-title">
                    {gallery.client || gallery.title}
                    <span
                      className={`gpill ${gallery.published ? "live" : "hidden"}`}
                    >
                      {gallery.published ? "Live" : "Hidden"}
                    </span>
                  </div>
                  <div className="g-meta">
                    {gallery.photoCount} photos · {fmtDate(gallery.createdAt)} ·{" "}
                    {templateName(gallery.template)}
                  </div>
                </div>

                <div>
                  <select
                    className="gselect"
                    value={gallery.template}
                    onChange={(e) =>
                      patch(gallery.slug, { template: e.target.value })
                    }
                    disabled={busySlug === gallery.slug}
                    aria-label="Template"
                  >
                    {TEMPLATES.map((template) => (
                      <option key={template.id} value={template.id}>
                        {template.name}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="g-actions">
                  <button
                    className="glink accent"
                    onClick={() => copy(gallery)}
                  >
                    {copied === gallery.slug ? "Copied ✓" : "Copy link"}
                  </button>
                  {gallery.storage === "r2" && (
                    <button
                      className="glink"
                      onClick={() => openUpload(gallery.slug)}
                      disabled={uploadBusy && uploadSlug === gallery.slug}
                    >
                      {uploadBusy && uploadSlug === gallery.slug
                        ? "Uploading…"
                        : "Add photos"}
                    </button>
                  )}
                  <button
                    className="glink"
                    onClick={() =>
                      patch(gallery.slug, { published: !gallery.published })
                    }
                    disabled={busySlug === gallery.slug}
                  >
                    {gallery.published ? "Hide" : "Publish"}
                  </button>
                  <button
                    className="glink"
                    onClick={() => patch(gallery.slug, {})}
                    disabled={busySlug === gallery.slug}
                  >
                    Refresh
                  </button>
                  <Link className="glink" href={gallery.shareUrl}>
                    Open →
                  </Link>
                  <button
                    className="glink danger"
                    onClick={() => remove(gallery)}
                    disabled={busySlug === gallery.slug}
                  >
                    Delete
                  </button>
                </div>
              </div>
            ))}
          </div>
      </>
    </>
  );
}
