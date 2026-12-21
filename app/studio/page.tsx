"use client";

import Link from "next/link";

import { useStudioUser } from "./studio-user";

export default function StudioOverview() {
  const me = useStudioUser();

  const startMs = new Date(me.created_at).getTime();
  const daysUsed = Math.max(
    0,
    Math.floor((Date.now() - startMs) / 86_400_000)
  );
  const daysLeft = Math.max(0, 30 - daysUsed);
  const trialPct = Math.min(100, (daysUsed / 30) * 100);
  const ended = daysLeft <= 0;

  return (
    <>
      <div className="studio-top">
        <div>
          <div className="kicker">STUDIO OVERVIEW</div>
          <h1 className="page-h1">{me.studio_name || "Your studio"}</h1>
          <p className="sub" style={{ margin: 0 }}>
            Signed in as <b>{me.email}</b>.
          </p>
        </div>
      </div>

      <div className="card trial-card">
        <div>
          <div className="role" style={{ color: "#9FD8B5" }}>
            {ended ? "Trial ended" : "30-day free trial"}
          </div>
          <div className="big">
            {ended ? "Trial ended" : `${daysLeft} day${daysLeft === 1 ? "" : "s"} left`}
          </div>
          <div className="bar">
            <i style={{ width: `${ended ? 100 : trialPct}%` }} />
          </div>
          <p style={{ color: "#B9CCC1", margin: "10px 0 0", fontSize: 13.5 }}>
            {ended
              ? "Pick a plan to keep events, galleries and Beam running."
              : "Full features on every product — no card needed to start."}
          </p>
        </div>
        <Link className="btn btn-primary" href="/pricing">
          {ended ? "Choose a plan" : "See plans"}
        </Link>
      </div>

      <div className="studio-stats">
        <div className="stat">
          <span>Plan</span>
          <b>Starter</b>
        </div>
        <div className="stat">
          <span>Member since</span>
          <b>
            {new Date(me.created_at).toLocaleDateString("en-IN", {
              day: "numeric",
              month: "short",
              year: "numeric",
            })}
          </b>
        </div>
        <div className="stat">
          <span>User ID</span>
          <b>#{me.id}</b>
        </div>
        <div className="stat">
          <span>Days in trial</span>
          <b>{Math.min(30, daysUsed)}</b>
        </div>
      </div>

      <div className="studio-grid">
        <div className="card">
          <div className="kicker">QUICK ACTIONS</div>
          <h3 className="ch-title" style={{ marginTop: 6 }}>
            Keep your studio current
          </h3>
          <div className="quick" style={{ marginTop: 14 }}>
            <Link className="btn btn-primary" href="/studio/profile">
              Edit profile
            </Link>
            <Link className="btn btn-secondary" href="/pricing">
              View pricing
            </Link>
          </div>
        </div>

        <div className="card">
          <div className="kicker">EVENTS</div>
          <h3 className="ch-title" style={{ marginTop: 6 }}>
            Live event galleries
          </h3>
          <p className="ch-desc" style={{ marginBottom: 0 }}>
            Connect a Google Drive folder, share one QR code, and let new
            photos appear on their own.
          </p>
          <div style={{ marginTop: 12 }}>
            <Link
              className="tag"
              href="/studio/events"
              style={{
                textDecoration: "none",
                background: "#E8EDFB",
                color: "var(--accent)",
              }}
            >
              Open events →
            </Link>
            <Link
              className="tag"
              href="/studio/galleries"
              style={{ textDecoration: "none" }}
            >
              Galleries →
            </Link>
          </div>
        </div>
      </div>
    </>
  );
}
