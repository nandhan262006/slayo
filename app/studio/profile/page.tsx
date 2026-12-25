"use client";

import { useState } from "react";

import { useStudioUser, useStudioUserUpdate } from "../studio-user";

export default function StudioProfile() {
  const me = useStudioUser();
  const update = useStudioUserUpdate();

  const [studioName, setStudioName] = useState(me.studio_name);
  const [status, setStatus] = useState<"idle" | "saving" | "saved" | "error">(
    "idle"
  );
  const [error, setError] = useState("");

  const dirty = studioName.trim() !== me.studio_name;

  const save = async (e: React.FormEvent) => {
    e.preventDefault();
    const token = localStorage.getItem("slayo_token");
    if (!token) {
      setStatus("error");
      setError("Your session expired — sign in again.");
      return;
    }

    setStatus("saving");
    setError("");
    try {
      const res = await fetch("/api/spring-auth/me", {
        method: "PATCH",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({ studio_name: studioName.trim() }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(
          typeof data.detail === "string" ? data.detail : "Could not save."
        );
      }
      update({ studio_name: data.studio_name });
      setStudioName(data.studio_name);
      setStatus("saved");
    } catch (err) {
      setStatus("error");
      setError(err instanceof Error ? err.message : "Could not save.");
    }
  };

  return (
    <>
      <div className="studio-top">
        <div>
          <div className="kicker">PROFILE</div>
          <h1 className="page-h1">Studio settings.</h1>
          <p className="sub" style={{ margin: 0 }}>
            Update how your studio appears across galleries, reels and TV films.
          </p>
        </div>
      </div>

      <form className="card" onSubmit={save}>
        <div className="fgroup">
          <label className="flabel" htmlFor="studio">
            Studio name
          </label>
          <input
            id="studio"
            className="field"
            value={studioName}
            onChange={(e) => {
              setStudioName(e.target.value);
              setStatus("idle");
            }}
            placeholder="Aura Studios"
            maxLength={120}
          />
        </div>

        {status === "saved" && (
          <p className="msg-ok" style={{ marginBottom: 14 }}>
            Saved. Your studio name is updated everywhere.
          </p>
        )}
        {status === "error" && (
          <p className="auth-err" style={{ marginBottom: 14 }}>
            {error}
          </p>
        )}

        <button
          className="btn btn-primary"
          disabled={status === "saving" || !dirty}
        >
          {status === "saving" ? "Saving…" : "Save changes"}
        </button>
      </form>

      <div className="card">
        <div className="kicker">ACCOUNT</div>
        <div className="studio-rows">
          <div className="studio-row">
            <span>Email</span>
            <b>{me.email}</b>
          </div>
          <div className="studio-row">
            <span>Member since</span>
            <b>
              {new Date(me.created_at).toLocaleDateString("en-IN", {
                day: "numeric",
                month: "long",
                year: "numeric",
              })}
            </b>
          </div>
          <div className="studio-row">
            <span>User ID</span>
            <b>#{me.id}</b>
          </div>
          <div className="studio-row">
            <span>Role</span>
            <b>{me.is_superadmin ? "Superadmin" : "Studio owner"}</b>
          </div>
        </div>
        <p className="under-btn" style={{ marginTop: 14 }}>
          Email changes need verification and are not editable here yet.
        </p>
      </div>
    </>
  );
}
