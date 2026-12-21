import type { Metadata } from "next";
import Link from "next/link";

import Topbar from "../components/Topbar";
import Footer from "../components/Footer";
import Reveal from "../components/Reveal";

export const metadata: Metadata = {
  title: "Pricing — SLAYO",
  description:
    "Simple monthly pricing for wedding studios. Start free for 30 days, no card required.",
};

export default function Pricing() {
  return (
    <>
      <Topbar />
      <main className="wrap">
        <section className="page-hero reveal">
          <div className="kicker">PRICING • MONTHLY</div>
          <h1 className="page-h1">Simple monthly pricing.</h1>
          <p className="sub">
            Start free for 30 days — no card. Upgrade when your first event
            goes live.
          </p>
        </section>

        <section className="section reveal">
          <div className="pricing-grid">
            <div className="card">
              <span className="tag">Starter</span>
              <div className="price">
                ₹0 <small>/ month</small>
              </div>
              <p className="ch-desc" style={{ marginTop: 8 }}>
                Try the full flow on one event.
              </p>
              <ul className="feat">
                <li>1 active event</li>
                <li>Up to 100 guests</li>
                <li>Gallery with SLAYO branding</li>
                <li>WhatsApp delivery</li>
              </ul>
              <div style={{ marginTop: 18 }}>
                <Link className="btn btn-secondary" href="/faq">
                  Start free
                </Link>
                <p className="under-btn">30 days free, no card</p>
              </div>
            </div>

            <div className="card card-hot">
              <span className="tag" style={{ background: "#E3EAFB", color: "var(--accent)" }}>
                Most popular
              </span>
              <div className="price">
                ₹1,499 <small>/ month</small>
              </div>
              <p className="ch-desc" style={{ marginTop: 8 }}>
                The full stack for working studios.
              </p>
              <ul className="feat">
                <li>Unlimited events and guests</li>
                <li>Beam live upload + ReelIt</li>
                <li>Your studio branding everywhere</li>
                <li>Renewal store with your markup</li>
              </ul>
              <div style={{ marginTop: 18 }}>
                <Link className="btn btn-primary" href="/faq">
                  Start free
                </Link>
                <p className="under-btn">30 days free, no card</p>
              </div>
            </div>

            <div className="card">
              <span className="tag">Studio Pro</span>
              <div className="price">
                ₹3,999 <small>/ month</small>
              </div>
              <p className="ch-desc" style={{ marginTop: 8 }}>
                For studios running city-scale volume.
              </p>
              <ul className="feat">
                <li>Everything in Studio</li>
                <li>Custom domain for galleries</li>
                <li>Team seats + roles</li>
                <li>Priority support</li>
              </ul>
              <div style={{ marginTop: 18 }}>
                <Link className="btn btn-secondary" href="/faq">
                  Start free
                </Link>
                <p className="under-btn">30 days free, no card</p>
              </div>
            </div>
          </div>

          <div style={{ maxWidth: 640, marginTop: 32 }}>
            <h2 style={{ fontSize: 26 }}>Pricing FAQ</h2>
            <details>
              <summary>Is the free trial really 30 days?</summary>
              <p>Yes — full features, no card. Downgrade to Starter after.</p>
            </details>
            <details>
              <summary>Can I switch plans mid-season?</summary>
              <p>Anytime. Upgrades apply instantly, downgrades next cycle.</p>
            </details>
            <details>
              <summary>How do I pay?</summary>
              <p>UPI or card, monthly. Cancel from the dashboard.</p>
            </details>
          </div>
        </section>
      </main>
      <Footer />
      <Reveal />
    </>
  );
}
