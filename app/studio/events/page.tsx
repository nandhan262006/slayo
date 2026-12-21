"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import QRCode from "qrcode";

import type { EventsConfig, StudioEvent } from "../../lib/event-types";

const fmtDate = (iso: string) =>
  new Date(iso).toLocaleDateString("en-IN", {
    day: "numeric",
    month: "short",
    year: "numeric",
  });

const fmtDateTime = (iso: string | null) => {
  if (!iso) return "Not yet";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "Not yet";
  return date.toLocaleString("en-IN", {
    day: "numeric",
    month: "short",
    hour: "numeric",
    minute: "2-digit",
  });
};

function detailOf(data: unknown): string | null {
  if (data && typeof data === "object" && "detail" in data) {
    const detail = (data as { detail?: unknown }).detail;
    if (typeof detail === "string" && detail.trim()) return detail;
  }
  return null;
}

function initials(name: string) {
  const letters = name
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() ?? "")
    .join("");
  return letters || "S";
}

function syncLabel(event: StudioEvent) {
  switch (event.syncStatus) {
    case "pending":
      return "Queued";
    case "importing":
      return event.syncTotal > 0
        ? `Importing ${Math.min(event.syncProcessed, event.syncTotal)}/${event.syncTotal}`
        : "Importing…";
    case "syncing":
      return "Syncing…";
    case "error":
      return "Sync failed";
    default:
      return "Synced";
  }
}

function syncTone(event: StudioEvent) {
  if (event.syncStatus === "ready") return "live";
  if (event.syncStatus === "error") return "error";
  return "busy";
}

type SortKey = "newest" | "oldest" | "name" | "photos";

export default function StudioEvents() {
  const [token, setToken] = useState<string | null>(null);
  const [events, setEvents] = useState<StudioEvent[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [config, setConfig] = useState<EventsConfig | null>(null);

  const [search, setSearch] = useState("");
  const [sort, setSort] = useState<SortKey>("newest");

  const [createOpen, setCreateOpen] = useState(false);
  const [form, setForm] = useState({ name: "", driveUrl: "" });
  const [createBusy, setCreateBusy] = useState(false);
  const [createError, setCreateError] = useState("");

  const [qrEvent, setQrEvent] = useState<StudioEvent | null>(null);
  const [qrUrl, setQrUrl] = useState("");

  const [renameEvent, setRenameEvent] = useState<StudioEvent | null>(null);
  const [renameName, setRenameName] = useState("");
  const [renameBusy, setRenameBusy] = useState(false);
  const [renameError, setRenameError] = useState("");

  const [busyId, setBusyId] = useState<number | null>(null);
  const [copiedId, setCopiedId] = useState<number | null>(null);

  useEffect(() => {
    setToken(localStorage.getItem("slayo_token"));
  }, []);

  const load = useCallback(async (silent = false) => {
    const tok = localStorage.getItem("slayo_token");
    if (!tok) return;
    if (!silent) setLoading(true);
    try {
      const res = await fetch("/api/events", {
        headers: { Authorization: `Bearer ${tok}` },
        cache: "no-store",
      });
      const data = await res.json().catch(() => null);
      if (!res.ok) {
        if (!silent) setError(detailOf(data) ?? "Could not load events.");
        return;
      }
      setEvents(Array.isArray(data) ? (data as StudioEvent[]) : []);
      if (!silent) setError("");
    } catch {
      if (!silent) setError("Could not load events.");
    } finally {
      if (!silent) setLoading(false);
    }
  }, []);

  const loadConfig = useCallback(async (tok: string) => {
    try {
      const res = await fetch("/api/events/config", {
        headers: { Authorization: `Bearer ${tok}` },
      });
      const data = await res.json().catch(() => null);
      if (res.ok && data) setConfig(data as EventsConfig);
    } catch {
      // Config is optional; the create form still works and shows server errors.
    }
  }, []);

  useEffect(() => {
    if (!token) return;
    void load(false);
    void loadConfig(token);

    const params = new URLSearchParams(window.location.search);
    const drive = params.get("drive");
    if (drive === "connected") {
      setNotice("Google Drive connected. You can now import private folders.");
    } else if (drive === "error") {
      setError("Google Drive connection failed. Please try again.");
    }
    if (drive) {
      params.delete("drive");
      const qs = params.toString();
      window.history.replaceState(
        null,
        "",
        window.location.pathname + (qs ? `?${qs}` : "")
      );
    }

    // Poll while the page is visible so progress, counts and last-sync times update.
    const timer = window.setInterval(() => {
      if (document.visibilityState === "visible") void load(true);
    }, 3500);
    return () => window.clearInterval(timer);
  }, [token, load, loadConfig]);

  useEffect(() => {
    if (!createOpen && !qrEvent && !renameEvent) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== "Escape") return;
      if (createBusy || renameBusy) return;
      setCreateOpen(false);
      setQrEvent(null);
      setRenameEvent(null);
    };
    window.addEventListener("keydown", onKey);
    document.body.style.overflow = "hidden";
    return () => {
      window.removeEventListener("keydown", onKey);
      document.body.style.overflow = "";
    };
  }, [createOpen, qrEvent, renameEvent, createBusy, renameBusy]);

  const galleryUrlOf = useCallback(
    (event: StudioEvent) => `${window.location.origin}${event.galleryPath}`,
    []
  );

  const makeQr = useCallback(async (url: string) => {
    return QRCode.toDataURL(url, {
      width: 1024,
      margin: 2,
      errorCorrectionLevel: "M",
      color: { dark: "#121316", light: "#ffffff" },
    });
  }, []);

  const downloadQrData = useCallback((event: StudioEvent, dataUrl: string) => {
    const anchor = document.createElement("a");
    anchor.href = dataUrl;
    anchor.download = `${event.slug}-qr.png`;
    document.body.appendChild(anchor);
    anchor.click();
    anchor.remove();
  }, []);

  const createEvent = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token || createBusy) return;
    const name = form.name.trim();
    const driveUrl = form.driveUrl.trim();
    if (!name) {
      setCreateError("Event name is required.");
      return;
    }
    if (!driveUrl) {
      setCreateError("Paste your Google Drive folder link.");
      return;
    }
    setCreateBusy(true);
    setCreateError("");
    try {
      const res = await fetch("/api/events", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({ name, driveUrl }),
      });
      const data = await res.json().catch(() => null);
      if (!res.ok) {
        setCreateError(detailOf(data) ?? "Could not create the event.");
        return;
      }
      setEvents((prev) => [data as StudioEvent, ...prev]);
      setForm({ name: "", driveUrl: "" });
      setCreateOpen(false);
      void load(true);
    } catch {
      setCreateError("Could not create the event. Check the connection and try again.");
    } finally {
      setCreateBusy(false);
    }
  };

  const connectDrive = async () => {
    if (!token) return;
    setCreateError("");
    try {
      const res = await fetch("/api/events/drive/connect", {
        headers: { Authorization: `Bearer ${token}` },
      });
      const data = await res.json().catch(() => null);
      const url =
        data && typeof (data as { url?: unknown }).url === "string"
          ? (data as { url: string }).url
          : null;
      if (!res.ok || !url) {
        setCreateError(detailOf(data) ?? "Could not start Google Drive connection.");
        return;
      }
      window.location.href = url;
    } catch {
      setCreateError("Could not start Google Drive connection.");
    }
  };

  const refreshDrive = async (event: StudioEvent) => {
    if (!token) return;
    setBusyId(event.id);
    setError("");
    try {
      const res = await fetch(`/api/events/${event.id}/sync`, {
        method: "POST",
        headers: { Authorization: `Bearer ${token}` },
      });
      const data = await res.json().catch(() => null);
      if (!res.ok) {
        setError(detailOf(data) ?? "Could not refresh the Drive folder.");
        return;
      }
      const returned = data as StudioEvent;
      setEvents((prev) =>
        prev.map((item) =>
          item.id === event.id
            ? {
                ...item,
                ...returned,
                syncStatus: item.lastSyncedAt ? "syncing" : "importing",
              }
            : item
        )
      );
    } catch {
      setError("Could not refresh the Drive folder.");
    } finally {
      setBusyId(null);
    }
  };

  const openRename = (event: StudioEvent) => {
    setRenameEvent(event);
    setRenameName(event.name);
    setRenameError("");
  };

  const submitRename = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token || !renameEvent || renameBusy) return;
    const name = renameName.trim();
    if (!name) {
      setRenameError("Event name is required.");
      return;
    }
    setRenameBusy(true);
    setRenameError("");
    try {
      const res = await fetch(`/api/events/${renameEvent.id}`, {
        method: "PATCH",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({ name }),
      });
      const data = await res.json().catch(() => null);
      if (!res.ok) {
        setRenameError(detailOf(data) ?? "Could not rename the event.");
        return;
      }
      const updated = data as StudioEvent;
      setEvents((prev) =>
        prev.map((item) => (item.id === renameEvent.id ? updated : item))
      );
      setRenameEvent(null);
    } catch {
      setRenameError("Could not rename the event.");
    } finally {
      setRenameBusy(false);
    }
  };

  const removeEvent = async (event: StudioEvent) => {
    if (!token) return;
    if (
      !window.confirm(
        `Delete "${event.name}"? Its gallery link and QR code will stop working.`
      )
    ) {
      return;
    }
    setBusyId(event.id);
    setError("");
    try {
      const res = await fetch(`/api/events/${event.id}`, {
        method: "DELETE",
        headers: { Authorization: `Bearer ${token}` },
      });
      if (!res.ok) {
        const data = await res.json().catch(() => null);
        setError(detailOf(data) ?? "Could not delete the event.");
        return;
      }
      setEvents((prev) => prev.filter((item) => item.id !== event.id));
      if (qrEvent?.id === event.id) setQrEvent(null);
      if (renameEvent?.id === event.id) setRenameEvent(null);
    } catch {
      setError("Could not delete the event.");
    } finally {
      setBusyId(null);
    }
  };

  const copyLink = async (event: StudioEvent) => {
    try {
      await navigator.clipboard.writeText(galleryUrlOf(event));
      setCopiedId(event.id);
      window.setTimeout(() => {
        setCopiedId((current) => (current === event.id ? null : current));
      }, 1600);
    } catch {
      setError("Could not copy the link. Copy it from the QR window instead.");
    }
  };

  const openQr = async (event: StudioEvent) => {
    setQrEvent(event);
    setQrUrl("");
    try {
      setQrUrl(await makeQr(galleryUrlOf(event)));
    } catch {
      setQrEvent(null);
      setError("Could not create the QR code.");
    }
  };

  const downloadQr = async (event: StudioEvent) => {
    try {
      const dataUrl = await makeQr(galleryUrlOf(event));
      downloadQrData(event, dataUrl);
    } catch {
      setError("Could not create the QR code.");
    }
  };

  const shareGallery = async (event: StudioEvent) => {
    const url = galleryUrlOf(event);
    if (typeof navigator !== "undefined" && navigator.share) {
      try {
        await navigator.share({
          title: event.name,
          text: `View photos from ${event.name}`,
          url,
        });
        return;
      } catch (shareError) {
        if (
          shareError instanceof DOMException &&
          shareError.name === "AbortError"
        ) {
          return;
        }
      }
    }
    await copyLink(event);
  };

  const visibleEvents = useMemo(() => {
    const q = search.trim().toLowerCase();
    const filtered = q
      ? events.filter((event) => event.name.toLowerCase().includes(q))
      : events;
    const sorted = [...filtered];
    sorted.sort((a, b) => {
      if (sort === "name") return a.name.localeCompare(b.name);
      if (sort === "photos") return b.photoCount - a.photoCount;
      if (sort === "oldest") {
        return new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime();
      }
      return new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime();
    });
    return sorted;
  }, [events, search, sort]);

  const openCreate = () => {
    setCreateError("");
    setCreateOpen(true);
  };

  return (
    <>
      <div className="studio-top">
        <div>
          <div className="kicker">EVENTS</div>
          <h1 className="page-h1">Events</h1>
          <p className="sub" style={{ margin: 0 }}>
            Manage your photography events and live galleries.
          </p>
        </div>
        <button className="btn btn-primary" type="button" onClick={openCreate}>
          + Create Event
        </button>
      </div>

      {notice && <p className="msg-ok">{notice}</p>}
      {error && <p className="admin-err">{error}</p>}

      <div className="ev-toolbar">
        <input
          className="field ev-search"
          type="search"
          placeholder="Search events…"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          aria-label="Search events"
        />
        <select
          className="field ev-sort"
          value={sort}
          onChange={(e) => setSort(e.target.value as SortKey)}
          aria-label="Sort events"
        >
          <option value="newest">Newest first</option>
          <option value="oldest">Oldest first</option>
          <option value="name">Name A–Z</option>
          <option value="photos">Most photos</option>
        </select>
      </div>

      {loading && events.length === 0 && (
        <div className="card ev-empty">
          <p className="sub" style={{ margin: 0 }}>
            Loading events…
          </p>
        </div>
      )}

      {!loading && events.length === 0 && (
        <div className="card ev-empty">
          <span className="ev-empty-mark">◎</span>
          <h3>No events yet</h3>
          <p>
            Create an event from a Google Drive folder. Slayo imports the
            photos, builds the gallery, and makes one permanent QR code.
          </p>
          <button className="btn btn-primary" type="button" onClick={openCreate}>
            + Create Event
          </button>
        </div>
      )}

      {events.length > 0 && visibleEvents.length === 0 && (
        <div className="card ev-empty">
          <h3>No events match your search</h3>
          <p>Try a different name.</p>
        </div>
      )}

      {visibleEvents.length > 0 && (
        <div className="ev-grid">
          {visibleEvents.map((event) => {
            const progressPct =
              event.syncTotal > 0
                ? Math.max(
                    4,
                    Math.min(100, (event.syncProcessed / event.syncTotal) * 100)
                  )
                : 35;
            const inProgress =
              event.syncStatus === "pending" ||
              event.syncStatus === "importing" ||
              event.syncStatus === "syncing";
            return (
              <article className="ev-card" key={event.id}>
                <div className="ev-cover">
                  {event.coverUrl ? (
                    <img
                      src={event.coverUrl}
                      alt={`${event.name} cover`}
                      loading="lazy"
                    />
                  ) : (
                    <span className="ev-cover-ph">{initials(event.name)}</span>
                  )}
                  <span className={`ev-pill ${syncTone(event)}`}>
                    {syncLabel(event)}
                  </span>
                </div>

                <div className="ev-body">
                  <div className="ev-head">
                    <h2 className="ev-name">{event.name}</h2>
                    <span className="ev-date">
                      Created {fmtDate(event.createdAt)}
                    </span>
                  </div>

                  <div className="ev-meta">
                    <span>
                      {event.photoCount}{" "}
                      {event.photoCount === 1 ? "photo" : "photos"}
                    </span>
                    <span className="ev-dot">·</span>
                    <span>
                      Drive:{" "}
                      {event.syncStatus === "error" ? "Needs attention" : "Connected"}
                    </span>
                    <span className="ev-dot">·</span>
                    <span>
                      Last sync: {fmtDateTime(event.lastSyncedAt)}
                    </span>
                  </div>

                  {inProgress && (
                    <div className="ev-progress" aria-hidden="true">
                      <i style={{ width: `${progressPct}%` }} />
                    </div>
                  )}

                  {event.syncStatus === "error" && event.lastSyncError && (
                    <p className="ev-card-err">{event.lastSyncError}</p>
                  )}
                  {event.syncStatus === "ready" && event.lastSyncError && (
                    <p className="ev-card-warn">{event.lastSyncError}</p>
                  )}

                  <div className="ev-actions">
                    <Link
                      className="ev-btn primary"
                      href={event.galleryPath}
                      target="_blank"
                      rel="noreferrer"
                    >
                      Open Gallery
                    </Link>
                    <button
                      className="ev-btn"
                      type="button"
                      onClick={() => void openQr(event)}
                    >
                      View QR Code
                    </button>
                    <button
                      className="ev-link"
                      type="button"
                      onClick={() => void downloadQr(event)}
                    >
                      Download QR
                    </button>
                    <button
                      className="ev-link"
                      type="button"
                      onClick={() => void copyLink(event)}
                    >
                      {copiedId === event.id ? "Copied ✓" : "Copy Gallery Link"}
                    </button>
                    <button
                      className="ev-link"
                      type="button"
                      onClick={() => void refreshDrive(event)}
                      disabled={busyId === event.id}
                    >
                      {busyId === event.id ? "Starting…" : "Refresh Drive"}
                    </button>
                    <button
                      className="ev-link"
                      type="button"
                      onClick={() => openRename(event)}
                    >
                      Rename Event
                    </button>
                    <button
                      className="ev-link danger"
                      type="button"
                      onClick={() => void removeEvent(event)}
                      disabled={busyId === event.id}
                    >
                      Delete Event
                    </button>
                  </div>
                </div>
              </article>
            );
          })}
        </div>
      )}

      {/* Create event modal */}
      {createOpen && (
        <div
          className="ev-modal-back"
          role="presentation"
          onMouseDown={(e) => {
            if (e.target === e.currentTarget && !createBusy) setCreateOpen(false);
          }}
        >
          <div
            className="ev-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="ev-create-title"
          >
            <button
              className="ev-x"
              type="button"
              onClick={() => setCreateOpen(false)}
              aria-label="Close"
              disabled={createBusy}
            >
              ×
            </button>
            <div className="kicker">NEW EVENT</div>
            <h2 id="ev-create-title" className="ev-modal-title">
              Create event
            </h2>
            <p className="ev-modal-sub">
              Connect a Google Drive folder. Slayo imports the photos and builds
              a live gallery with one permanent QR code.
            </p>
            <form onSubmit={createEvent}>
              <div className="fgroup">
                <label className="flabel" htmlFor="ev-name">
                  Event name
                </label>
                <input
                  id="ev-name"
                  className="field"
                  placeholder="e.g. Akshaya Wedding"
                  value={form.name}
                  onChange={(e) =>
                    setForm((prev) => ({ ...prev, name: e.target.value }))
                  }
                  maxLength={200}
                  autoFocus
                  disabled={createBusy}
                />
              </div>
              <div className="fgroup">
                <label className="flabel" htmlFor="ev-drive">
                  Google Drive folder link
                </label>
                <input
                  id="ev-drive"
                  className="field"
                  placeholder="Paste your Google Drive folder link"
                  value={form.driveUrl}
                  onChange={(e) =>
                    setForm((prev) => ({ ...prev, driveUrl: e.target.value }))
                  }
                  disabled={createBusy}
                />
                <p className="gallery-hint">
                  Share the folder as “Anyone with the link” (Viewer), or
                  connect your Google Drive account for private folders.
                </p>
              </div>

              <div className="ev-drive-row">
                {config?.driveConnected ? (
                  <span className="ev-connected">✓ Google Drive connected</span>
                ) : config?.oauthAvailable ? (
                  <button
                    type="button"
                    className="ev-link accent"
                    onClick={() => void connectDrive()}
                    disabled={createBusy}
                  >
                    Connect Google Drive for private folders
                  </button>
                ) : null}
              </div>

              {createError && <p className="admin-err">{createError}</p>}

              <div className="ev-modal-actions">
                <button
                  type="button"
                  className="btn ev-cancel"
                  onClick={() => setCreateOpen(false)}
                  disabled={createBusy}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn btn-primary"
                  disabled={createBusy}
                >
                  {createBusy ? "Creating…" : "Create Event"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* QR modal */}
      {qrEvent && (
        <div
          className="ev-modal-back"
          role="presentation"
          onMouseDown={(e) => {
            if (e.target === e.currentTarget) setQrEvent(null);
          }}
        >
          <div
            className="ev-modal ev-modal-qr"
            role="dialog"
            aria-modal="true"
            aria-labelledby="ev-qr-title"
          >
            <button
              className="ev-x"
              type="button"
              onClick={() => setQrEvent(null)}
              aria-label="Close"
            >
              ×
            </button>
            <div className="kicker">EVENT QR CODE</div>
            <h2 id="ev-qr-title" className="ev-modal-title">
              {qrEvent.name}
            </h2>
            <p className="ev-modal-sub">
              This QR code opens your live gallery. It never changes when new
              photos are added.
            </p>
            <div className="ev-qr-box">
              {qrUrl ? (
                <img
                  src={qrUrl}
                  alt={`QR code for ${qrEvent.name}`}
                  className="ev-qr-img"
                />
              ) : (
                <span className="ev-qr-loading">Making QR code…</span>
              )}
            </div>
            <code className="ev-qr-url">{galleryUrlOf(qrEvent)}</code>
            <div className="ev-modal-actions ev-qr-actions">
              <button
                type="button"
                className="btn btn-primary"
                disabled={!qrUrl}
                onClick={() => downloadQrData(qrEvent, qrUrl)}
              >
                Download PNG
              </button>
              <button
                type="button"
                className="ev-btn"
                onClick={() => void copyLink(qrEvent)}
              >
                {copiedId === qrEvent.id ? "Copied ✓" : "Copy Gallery Link"}
              </button>
              <button
                type="button"
                className="ev-btn"
                onClick={() => void shareGallery(qrEvent)}
              >
                Share Gallery
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Rename modal */}
      {renameEvent && (
        <div
          className="ev-modal-back"
          role="presentation"
          onMouseDown={(e) => {
            if (e.target === e.currentTarget && !renameBusy) setRenameEvent(null);
          }}
        >
          <div
            className="ev-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="ev-rename-title"
          >
            <button
              className="ev-x"
              type="button"
              onClick={() => setRenameEvent(null)}
              aria-label="Close"
              disabled={renameBusy}
            >
              ×
            </button>
            <div className="kicker">RENAME</div>
            <h2 id="ev-rename-title" className="ev-modal-title">
              Rename event
            </h2>
            <p className="ev-modal-sub">
              The gallery link and QR code stay the same.
            </p>
            <form onSubmit={submitRename}>
              <div className="fgroup">
                <label className="flabel" htmlFor="ev-rename">
                  Event name
                </label>
                <input
                  id="ev-rename"
                  className="field"
                  value={renameName}
                  onChange={(e) => setRenameName(e.target.value)}
                  maxLength={200}
                  autoFocus
                  disabled={renameBusy}
                />
              </div>
              {renameError && <p className="admin-err">{renameError}</p>}
              <div className="ev-modal-actions">
                <button
                  type="button"
                  className="btn ev-cancel"
                  onClick={() => setRenameEvent(null)}
                  disabled={renameBusy}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn btn-primary"
                  disabled={renameBusy}
                >
                  {renameBusy ? "Saving…" : "Save name"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </>
  );
}
