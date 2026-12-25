"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";

const ERRORS: Record<string, string> = {
  google_disabled: "Google sign-in isn't set up yet on the server.",
  google_failed: "Google sign-in failed. Try again.",
  google_unverified: "Your Google email isn't verified.",
};

type Mode = "login" | "register";
type Step = "form" | "verify";

function storeAndGo(token: string) {
  localStorage.setItem("slayo_token", token);
  window.location.href = "/studio";
}

export default function AuthForm({ initialError }: { initialError?: string }) {
  const router = useRouter();
  const [mode, setMode] = useState<Mode>("login");
  const [step, setStep] = useState<Step>("form");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [studio, setStudio] = useState("");
  const [code, setCode] = useState("");
  const [verifyEmail, setVerifyEmail] = useState("");
  const [resendIn, setResendIn] = useState(0);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState(initialError ? ERRORS[initialError] ?? initialError : "");
  const [busy, setBusy] = useState(false);
  const [verifying, setVerifying] = useState(false);
  const [googleEnabled, setGoogleEnabled] = useState(false);

  useEffect(() => {
    fetch("/api/spring-auth/google/status")
      .then((r) => r.json())
      .then((d) => setGoogleEnabled(!!d.enabled))
      .catch(() => setGoogleEnabled(false));
  }, []);

  useEffect(() => {
    const token = localStorage.getItem("slayo_token");
    if (token) {
      router.replace("/studio");
    }
  }, [router]);

  useEffect(() => {
    if (resendIn <= 0) return;
    const id = setTimeout(() => setResendIn((n) => n - 1), 1000);
    return () => clearTimeout(id);
  }, [resendIn]);

  const startVerify = (address: string, message: string) => {
    setVerifyEmail(address);
    setCode("");
    setStep("verify");
    setError("");
    setNotice(message);
    setResendIn(30);
  };

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const endpoint = mode === "login" ? "/api/spring-auth/login" : "/api/spring-auth/register";
      const body =
        mode === "login"
          ? { email, password }
          : { email, password, studio_name: studio };
      const res = await fetch(endpoint, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(body),
      });
      const data = await res.json().catch(() => ({}));

      if (mode === "register" && res.status === 201) {
        startVerify(email, `We sent a 6-digit code to ${email}.`);
        return;
      }

      if (!res.ok) {
        const detail = typeof data.detail === "string" ? data.detail : "";
        if (mode === "login" && res.status === 403 && detail === "email_unverified") {
          startVerify(email, `Confirm your email to finish signing in. We sent a code to ${email}.`);
          return;
        }
        setError(
          mode === "login"
            ? detail || "Invalid credentials."
            : detail || "Check your details and try again."
        );
        return;
      }

      storeAndGo(data.access_token);
    } catch {
      setError("Can't reach the auth service. Is it running on :8001?");
    } finally {
      setBusy(false);
    }
  };

  const resend = async () => {
    if (resendIn > 0 || busy) return;
    setBusy(true);
    setError("");
    try {
      const res = await fetch("/api/spring-auth/otp/request", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email: verifyEmail }),
      });
      if (!res.ok) {
        setError("Couldn't resend the code yet. Wait a moment and try again.");
        return;
      }
      setNotice(`A new code is on its way to ${verifyEmail}.`);
      setResendIn(30);
    } catch {
      setError("Couldn't resend the code. Try again.");
    } finally {
      setBusy(false);
    }
  };

  const verify = async (e: React.FormEvent) => {
    e.preventDefault();
    setVerifying(true);
    setError("");
    try {
      const res = await fetch("/api/spring-auth/otp/verify", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email: verifyEmail, code }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        const detail = typeof data.detail === "string" ? data.detail : "";
        setError(
          detail === "too_many_attempts"
            ? "Too many attempts. Request a new code."
            : detail === "invalid_code"
              ? "That code is incorrect or expired."
              : detail || "Couldn't verify that code."
        );
        return;
      }
      storeAndGo(data.access_token);
    } catch {
      setError("Can't reach the auth service. Is it running on :8001?");
    } finally {
      setVerifying(false);
    }
  };

  if (step === "verify") {
    return (
      <div className="card">
        <div className="auth-head">
          <div className="kicker">VERIFY EMAIL</div>
          <h2 className="page-h1" style={{ fontSize: "1.5rem" }}>
            Check your inbox.
          </h2>
        </div>

        <p className="sub" style={{ marginTop: 0 }}>
          We sent a 6-digit code to <strong>{verifyEmail}</strong>.
        </p>

        {notice && <p className="auth-ok">{notice}</p>}
        {error && <p className="auth-err">{error}</p>}

        <form onSubmit={verify}>
          <div className="fgroup">
            <label className="flabel" htmlFor="code">
              Verification code
            </label>
            <input
              id="code"
              className="field"
              inputMode="numeric"
              autoComplete="one-time-code"
              pattern="\d{6}"
              maxLength={6}
              required
              value={code}
              onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))}
              placeholder="000000"
            />
          </div>
          <button
            className="btn btn-primary"
            style={{ width: "100%" }}
            disabled={verifying || code.length !== 6}
          >
            {verifying ? "Verifying…" : "Verify & sign in"}
          </button>
        </form>

        <div className="auth-div">or</div>

        <button
          type="button"
          className="btn-google"
          onClick={resend}
          disabled={resendIn > 0 || busy}
          style={{ opacity: resendIn > 0 ? 0.5 : 1, cursor: resendIn > 0 ? "not-allowed" : "pointer" }}
        >
          {resendIn > 0 ? `Resend code in ${resendIn}s` : "Resend code"}
        </button>

        <p className="auth-note">
          Wrong email?{" "}
          <button
            type="button"
            className="link-btn"
            onClick={() => {
              setStep("form");
              setNotice("");
              setError("");
            }}
          >
            Use a different account
          </button>
        </p>
      </div>
    );
  }

  return (
    <div className="card">
      <div className="auth-tabs">
        <button
          className={`tag tag-btn ${mode === "login" ? "on" : ""}`}
          onClick={() => {
            setMode("login");
            setError("");
          }}
        >
          Sign in
        </button>
        <button
          className={`tag tag-btn ${mode === "register" ? "on" : ""}`}
          onClick={() => {
            setMode("register");
            setError("");
          }}
        >
          Create account
        </button>
      </div>

      {error && <p className="auth-err">{error}</p>}

      <form onSubmit={submit}>
        {mode === "register" && (
          <div className="fgroup">
            <label className="flabel" htmlFor="studio">
              Studio name
            </label>
            <input
              id="studio"
              className="field"
              value={studio}
              onChange={(e) => setStudio(e.target.value)}
              placeholder="Aura Studios"
              maxLength={120}
            />
          </div>
        )}
        <div className="fgroup">
          <label className="flabel" htmlFor="email">
            Email
          </label>
          <input
            id="email"
            className="field"
            type="email"
            required
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder="you@studio.com"
          />
        </div>
        <div className="fgroup">
          <label className="flabel" htmlFor="password">
            Password
          </label>
          <input
            id="password"
            className="field"
            type="password"
            required
            minLength={8}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder={mode === "register" ? "8+ characters" : "••••••••"}
          />
        </div>
        <button className="btn btn-primary" style={{ width: "100%" }} disabled={busy}>
          {busy ? "Working…" : mode === "login" ? "Sign in" : "Create account"}
        </button>
      </form>

      <div className="auth-div">or</div>

      {googleEnabled ? (
        <a className="btn-google" href="/api/spring-auth/google/login">
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path
              fill="#4285F4"
              d="M23.5 12.3c0-.9-.1-1.7-.2-2.5H12v4.8h6.5a5.6 5.6 0 0 1-2.4 3.6v3h3.9c2.3-2.1 3.5-5.2 3.5-8.9z"
            />
            <path
              fill="#34A853"
              d="M12 24c3.2 0 6-1.1 8-2.9l-3.9-3a7.2 7.2 0 0 1-10.7-3.8H1.4v3.1A12 12 0 0 0 12 24z"
            />
            <path
              fill="#FBBC05"
              d="M5.4 14.3a7.2 7.2 0 0 1 0-4.6V6.6H1.4a12 12 0 0 0 0 10.8l4-3.1z"
            />
            <path
              fill="#EA4335"
              d="M12 4.8c1.8 0 3.4.6 4.6 1.8l3.5-3.5A12 12 0 0 0 1.4 6.6l4 3.1A7.2 7.2 0 0 1 12 4.8z"
            />
          </svg>
          Continue with Google
        </a>
      ) : (
        <span className="btn-google" style={{ opacity: 0.45, cursor: "not-allowed" }}>
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path
              fill="#9AA0A8"
              d="M23.5 12.3c0-.9-.1-1.7-.2-2.5H12v4.8h6.5a5.6 5.6 0 0 1-2.4 3.6v3h3.9c2.3-2.1 3.5-5.2 3.5-8.9z"
            />
            <path
              fill="#9AA0A8"
              d="M12 24c3.2 0 6-1.1 8-2.9l-3.9-3a7.2 7.2 0 0 1-10.7-3.8H1.4v3.1A12 12 0 0 0 12 24z"
            />
            <path
              fill="#9AA0A8"
              d="M5.4 14.3a7.2 7.2 0 0 1 0-4.6V6.6H1.4a12 12 0 0 0 0 10.8l4-3.1z"
            />
            <path
              fill="#9AA0A8"
              d="M12 4.8c1.8 0 3.4.6 4.6 1.8l3.5-3.5A12 12 0 0 0 1.4 6.6l4 3.1A7.2 7.2 0 0 1 12 4.8z"
            />
          </svg>
          Google sign-in not configured
        </span>
      )}

      <p className="auth-note">
        Photographer accounts only — guests join galleries by QR.{" "}
        <Link href="/pricing">Pricing</Link>
      </p>
    </div>
  );
}
