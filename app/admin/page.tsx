"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";

import Topbar from "../components/Topbar";
import Footer from "../components/Footer";

type User = {
  id: number;
  email: string;
  studio_name: string;
  is_superadmin: boolean;
  created_at: string;
};

type Stats = {
  total_users: number;
  total_studios: number;
  admins: number;
  joined_this_month: number;
};

const errMsg = (e: unknown) => (e instanceof Error ? e.message : "Something went wrong");

export default function AdminPage() {
  const router = useRouter();
  const [state, setState] = useState<"loading" | "ready" | "forbidden">("loading");
  const [me, setMe] = useState<User | null>(null);
  const [users, setUsers] = useState<User[]>([]);
  const [stats, setStats] = useState<Stats | null>(null);
  const [error, setError] = useState("");
  const [busyId, setBusyId] = useState<number | null>(null);

  const load = useCallback(async (token: string) => {
    const auth = { Authorization: `Bearer ${token}` };
    const [usersRes, statsRes] = await Promise.all([
      fetch("/api/spring-auth/admin/users", { headers: auth }),
      fetch("/api/spring-auth/admin/stats", { headers: auth }),
    ]);
    if (!usersRes.ok || !statsRes.ok) throw new Error("Failed to load admin data");
    setUsers(await usersRes.json());
    setStats(await statsRes.json());
    setState("ready");
  }, []);

  useEffect(() => {
    const token = localStorage.getItem("slayo_token");
    if (!token) {
      router.replace("/login");
      return;
    }
    fetch("/api/spring-auth/me", { headers: { Authorization: `Bearer ${token}` } })
      .then((r) => {
        if (!r.ok) throw new Error(String(r.status));
        return r.json();
      })
      .then((user: User) => {
        setMe(user);
        if (!user.is_superadmin) {
          setState("forbidden");
          return;
        }
        return load(token);
      })
      .catch((e) => {
        setError(errMsg(e));
        setState("forbidden");
      });
  }, [router, load]);

  const remove = async (user: User) => {
    if (!confirm(`Delete ${user.email}? This cannot be undone.`)) return;
    const token = localStorage.getItem("slayo_token");
    if (!token) return;
    setBusyId(user.id);
    setError("");
    try {
      const res = await fetch(`/api/spring-auth/admin/users/${user.id}`, {
        method: "DELETE",
        headers: { Authorization: `Bearer ${token}` },
      });
      if (!res.ok) {
        const data = await res.json().catch(() => ({}));
        throw new Error(
          typeof data.detail === "string" ? data.detail : "Delete failed"
        );
      }
      await load(token);
    } catch (e) {
      setError(errMsg(e));
    } finally {
      setBusyId(null);
    }
  };

  const signOut = () => {
    localStorage.removeItem("slayo_token");
    router.push("/login");
  };

  return (
    <>
      <Topbar />
      <div className="wrap">
        {state === "loading" && (
          <div className="auth-wrap">
            <p className="sub">Checking your access…</p>
          </div>
        )}

        {state === "forbidden" && (
          <div className="auth-wrap">
            <div className="kicker">RESTRICTED</div>
            <h1 className="page-h1">Admins only.</h1>
            <p className="sub">
              This area is reserved for SLAYO superadmins.{" "}
              {error && <span className="admin-err">{error}</span>}
            </p>
            <div style={{ display: "flex", gap: 10, marginTop: 18 }}>
              <button className="btn btn-secondary" onClick={signOut}>
                Sign out
              </button>
            </div>
          </div>
        )}

        {state === "ready" && me && (
          <div className="admin-shell">
            <div className="admin-head">
              <div>
                <div className="kicker">SUPERADMIN</div>
                <h1 className="page-h1">Studio control room.</h1>
                <p className="sub">
                  Signed in as <b>{me.email}</b>. Manage every SLAYO account.
                </p>
              </div>
              <button className="btn btn-secondary" onClick={signOut}>
                Sign out
              </button>
            </div>

            {stats && (
              <div className="admin-stats">
                <div className="stat">
                  <span>Users</span>
                  <b>{stats.total_users}</b>
                </div>
                <div className="stat">
                  <span>Studios</span>
                  <b>{stats.total_studios}</b>
                </div>
                <div className="stat">
                  <span>Admins</span>
                  <b>{stats.admins}</b>
                </div>
                <div className="stat">
                  <span>New this month</span>
                  <b>{stats.joined_this_month}</b>
                </div>
              </div>
            )}

            {error && <p className="admin-err">{error}</p>}

            <div className="card admin-table-card">
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>ID</th>
                    <th>Email</th>
                    <th>Studio</th>
                    <th>Role</th>
                    <th>Joined</th>
                    <th></th>
                  </tr>
                </thead>
                <tbody>
                  {users.map((u) => (
                    <tr key={u.id}>
                      <td className="mono">{u.id}</td>
                      <td>
                        {u.email}
                        {u.id === me.id && <span className="pill">you</span>}
                      </td>
                      <td>{u.studio_name || "—"}</td>
                      <td>
                        {u.is_superadmin ? (
                          <span className="tag tag-admin">superadmin</span>
                        ) : (
                          <span className="tag">member</span>
                        )}
                      </td>
                      <td className="muted">
                        {new Date(u.created_at).toLocaleDateString("en-IN")}
                      </td>
                      <td className="right">
                        <button
                          className="btn btn-danger"
                          disabled={u.id === me.id || busyId === u.id}
                          onClick={() => remove(u)}
                        >
                          {busyId === u.id ? "Deleting…" : "Delete"}
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </div>
      <Footer />
    </>
  );
}
