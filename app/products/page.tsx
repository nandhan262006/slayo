import type { Metadata } from "next";
import Link from "next/link";

import Topbar from "../components/Topbar";
import Footer from "../components/Footer";
import Reveal from "../components/Reveal";

export const metadata: Metadata = {
  title: "Products — SLAYO",
  description:
    "Gallery, Beam, ReelIt, culling, TV films, selling and manager — every tool from the QR at the door to the next booking, one account.",
};

export default function Products() {
  return (
    <>
      <Topbar />
      <main className="wrap">
        <section className="page-hero reveal">
          <div className="kicker">PRODUCTS • ONE ACCOUNT</div>
          <h1 className="page-h1">Six tools. One subscription.</h1>
          <p className="sub">
            Everything from the QR at the door to the next booking. Each product
            works solo — the bundle ties them into one flow.
          </p>
        </section>

        <section className="section reveal">
          <div className="cast">
            <div className="card cast-main products-main">
              <div>
                <span className="tag" style={{ background: "#1E4A38", color: "#BFE3CD" }}>
                  Ch 01–05
                </span>
                <h3>Gallery</h3>
                <p className="quote">
                  The whole guest journey — QR check-in to WhatsApp delivery to
                  gallery renewal.
                </p>
                <ul className="feat">
                  <li>QR standee + one-selfie check-in</li>
                  <li>Face-matched WhatsApp delivery</li>
                  <li>Studio-branded galleries with renewal store</li>
                </ul>
              </div>
            </div>

            <div className="card">
              <span className="tag">Ch 04</span>
              <h3>Beam</h3>
              <p className="ch-desc">
                Camera-to-cloud while you shoot. Guests get pinged before the
                dance floor fills.
              </p>
              <ul className="feat">
                <li>Wi-Fi / FTP ingest from camera body</li>
                <li>Live guest notifications as frames land</li>
                <li>No card reader runs at the back of the hall</li>
              </ul>
            </div>

            <div className="card">
              <span className="tag">Ch 06</span>
              <h3>ReelIt</h3>
              <p className="ch-desc">
                Personal, beat-synced reels with the studio mark. Built to be
                shared, not archived.
              </p>
              <ul className="feat">
                <li>Auto-cut to the music beat</li>
                <li>Studio watermark on every frame</li>
                <li>WhatsApp-ready, before guests get home</li>
              </ul>
            </div>
          </div>

          <div className="map-grid" style={{ marginTop: 14 }}>
            <div className="card">
              <span className="tag">Ch 07</span>
              <h3>Culling + Edit</h3>
              <p className="ch-desc">
                Offline on your laptop. 6,412 frames to 618 keepers by 1 AM.
              </p>
              <ul className="feat">
                <li>Burst grouping, blink and style flags</li>
                <li>Originals never leave the machine</li>
                <li>One click to publish the family set</li>
              </ul>
            </div>

            <div className="card">
              <span className="tag">Ch 08–09</span>
              <h3>TV + Selection</h3>
              <p className="ch-desc">
                Sunday film premiere on the family TV, and album picks without
                spreadsheets.
              </p>
              <ul className="feat">
                <li>4K gallery film, studio name up front</li>
                <li>Heart-based album selection</li>
                <li>Clean picks list lands in your dashboard</li>
              </ul>
            </div>

            <div className="card">
              <span className="tag">Ch 10–11</span>
              <h3>Selling + Manager</h3>
              <p className="ch-desc">
                Galleries earn again after the event, and guests become
                bookings.
              </p>
              <ul className="feat">
                <li>Renewal store: keep live 1 / 3 / 5 years</li>
                <li>Quote drafts from date, city, budget</li>
                <li>Booking pipeline with follow-ups</li>
              </ul>
            </div>
          </div>
        </section>

        <section className="cta reveal">
          <h2>Pick a plan, not a puzzle</h2>
          <p>Every product above, one monthly price. 30 days free • no card.</p>
          <div
            style={{
              display: "flex",
              gap: 10,
              justifyContent: "center",
              marginTop: 18,
              flexWrap: "wrap",
            }}
          >
            <Link className="btn btn-primary" href="/pricing">
              See pricing
            </Link>
          </div>
        </section>
      </main>
      <Footer />
      <Reveal />
    </>
  );
}
