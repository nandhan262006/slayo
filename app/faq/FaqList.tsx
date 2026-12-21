"use client";

import { useState } from "react";

type Faq = { cat: string; q: string; a: string };

const FAQS: Faq[] = [
  {
    cat: "Guests",
    q: "Do guests install anything?",
    a: "No. QR/link + browser selfie + WhatsApp link.",
  },
  {
    cat: "Guests",
    q: "How fast do guests get photos?",
    a: "As uploaded. Live upload notifies instantly.",
  },
  {
    cat: "Guests",
    q: "How does a guest join an event?",
    a: "Scan the QR at the door, add name + WhatsApp, one selfie. Done in under a minute.",
  },
  {
    cat: "Guests",
    q: "What if a guest skips the selfie at the door?",
    a: "They can join later from the same link. Face search only matches guests who opted in.",
  },
  {
    cat: "Guests",
    q: "Can guests see other people's photos?",
    a: "No. Each guest gets a personal gallery with only their face-matched photos.",
  },
  {
    cat: "Products",
    q: "Do originals leave the laptop?",
    a: "No. Cull offline, publish only picks.",
  },
  {
    cat: "Products",
    q: "Is branding included?",
    a: "Yes — gallery, photos, reels, TV carry studio name.",
  },
  {
    cat: "Products",
    q: "Single product or bundle?",
    a: "Both. Each works solo, bundle is one subscription.",
  },
  {
    cat: "Products",
    q: "Which product does the QR standee use?",
    a: "Gallery. Event creation generates a print-ready QR poster and table cards.",
  },
  {
    cat: "Products",
    q: "How does the album selection work?",
    a: "The couple hearts their favourites in the gallery. You get a clean list — no spreadsheets.",
  },
  {
    cat: "Products",
    q: "Can galleries earn after the wedding?",
    a: "Yes. After the free period, families can keep the gallery live for 1, 3 or 5 years — you set the markup.",
  },
  {
    cat: "Billing",
    q: "What's included in the free trial?",
    a: "Everything in Studio for 30 days, no card. After the trial, stay free on Starter or upgrade.",
  },
  {
    cat: "Billing",
    q: "How do payments work?",
    a: "Monthly subscription via UPI or card. Cancel from the dashboard, no calls.",
  },
  {
    cat: "Billing",
    q: "Can I switch plans mid-season?",
    a: "Anytime. Upgrades apply instantly; downgrades start the next cycle.",
  },
  {
    cat: "Tech",
    q: "Which cameras work with Beam?",
    a: "Any camera with Wi-Fi or FTP push — most pro bodies do. Frames flow over venue Wi-Fi to the cloud.",
  },
  {
    cat: "Tech",
    q: "What if the venue Wi-Fi is weak?",
    a: "Beam queues frames and sends when the connection recovers. Nothing is lost.",
  },
  {
    cat: "Tech",
    q: "Is guests' data safe?",
    a: "Selfies and faces are used only for matching within the event, and are deleted when the event ends.",
  },
];

const CATS = ["All", "Products", "Guests", "Billing", "Tech"];

export default function FaqList() {
  const [cat, setCat] = useState("All");
  const shown = cat === "All" ? FAQS : FAQS.filter((f) => f.cat === cat);

  return (
    <>
      <div style={{ display: "flex", gap: 4, flexWrap: "wrap", margin: "18px 0 20px" }}>
        {CATS.map((c) => (
          <button
            key={c}
            className={`tag tag-btn ${cat === c ? "on" : ""}`}
            onClick={() => setCat(c)}
          >
            {c}
          </button>
        ))}
      </div>

      <div>
        {shown.map((f) => (
          <details key={f.q} open={cat !== "All"}>
            <summary>
              {f.q} <span className="tag" style={{ marginLeft: 8 }}>{f.cat}</span>
            </summary>
            <p style={{ margin: "8px 0 0" }}>{f.a}</p>
          </details>
        ))}
        {shown.length === 0 && <p className="section-desc">Nothing here yet.</p>}
      </div>
    </>
  );
}
