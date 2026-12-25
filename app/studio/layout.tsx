"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";

import Topbar from "../components/Topbar";
import Footer from "../components/Footer";
import { StudioUserProvider, type Me } from "./studio-user";

export default function StudioLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  const router = useRouter();
  const pathname = usePathname();
  const [me, setMe] = useState<Me | null>(null);
  const [state, setState] = useState<"loading" | "ready" | "rejected">(
    "loading"
  );

  useEffect(() => {
    // Google flow lands here with the JWT in the URL fragment
    if (window.location.hash.startsWith("#token=")) {
      localStorage.setItem(
        "slayo_token",
        decodeURIComponent(window.location.hash.slice(7))
      );
      history.replaceState(null, "", window.location.pathname);
    }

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
      .then((user: Me) => {
        setMe(user);
        setState("ready");
      })
      .catch(() => {
        localStorage.removeItem("slayo_token");
        setState("rejected");
        router.replace("/login");
      });
  }, [router]);

  const signOut = () => {
    localStorage.removeItem("slayo_token");
    router.push("/login");
  };

  return (
    <>
      <Topbar />
      <div className="wrap">
        {state !== "ready" || !me ? (
          <div className="auth-wrap">
            <p className="sub">
              {state === "rejected"
                ? "Redirecting to login…"
                : "Checking your session…"}
            </p>
          </div>
        ) : (
          <StudioUserProvider user={me}>
            <div className="studio-shell">
              <aside className="studio-side">
                <div className="side-label">Studio</div>
                <nav className="studio-nav">
                  <Link
                    className={pathname === "/studio" ? "on" : ""}
                    href="/studio"
                  >
                    Overview
                  </Link>
                  <Link
                    className={pathname === "/studio/profile" ? "on" : ""}
                    href="/studio/profile"
                  >
                    Profile
                  </Link>
                  <Link
                    className={pathname === "/studio/events" ? "on" : ""}
                    href="/studio/events"
                  >
                    Events
                  </Link>
                  <Link
                    className={pathname === "/studio/galleries" ? "on" : ""}
                    href="/studio/galleries"
                  >
                    Galleries
                  </Link>
                  {me.is_superadmin && <Link href="/admin">Admin</Link>}
                  <button className="signout" onClick={signOut}>
                    Sign out
                  </button>
                </nav>
              </aside>
              <main className="studio-main">{children}</main>
            </div>
          </StudioUserProvider>
        )}
      </div>
      <Footer />
    </>
  );
}
