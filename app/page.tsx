import Image from "next/image";
import Link from "next/link";

import JourneyScript from "./JourneyScript";
import Topbar from "./components/Topbar";
import Footer from "./components/Footer";

export default function Home() {
  return (
    <>
      <div className="progress" id="progress" />
      <Topbar />

      <div className="wrap">
        <header className="hero">
          <div>
            <div
              style={{
                fontSize: 12,
                fontWeight: 800,
                letterSpacing: ".16em",
                color: "var(--accent)",
              }}
            >
              HOW IT WORKS • COLLEGE STUDY REBUILD
            </div>
            <h1>One wedding. Every photo delivered.</h1>
            <p className="sub">
              Follow photographer Arjun, guest Ananya, and couple Riya &amp;
              Aarav from QR scan to album and next booking.
            </p>
            <div style={{ display: "flex", gap: 10, flexWrap: "wrap" }}>
              <a className="btn btn-primary" href="#act1">
                See the flow
              </a>
              <a className="btn btn-secondary" href="#cast">
                Meet the story
              </a>
            </div>
          </div>
          <div className="hero-visual" aria-label="Live upload preview">
            <div className="live-row">
              <span className="live-dot" /> LIVE • 1,248 photos • Udaipur
            </div>
            <div className="upload-list">
              <div className="upload">
                <span>DSC_4183.JPG • 5.8 MB</span>
                <small>In gallery • 2.1s</small>
              </div>
              <div className="upload">
                <span>DSC_4184.JPG • 6.2 MB</span>
                <small>In gallery • 1.8s</small>
              </div>
              <div className="upload">
                <span>DSC_4185.JPG • 5.4 MB</span>
                <small>In gallery • 2.4s</small>
              </div>
            </div>
            <p style={{ color: "#9AA0A8", fontSize: 13 }}>
              Camera → cloud over Wi-Fi. Guests notified on WhatsApp as they
              appear.
            </p>
          </div>
        </header>

        <section className="section reveal" id="cast">
          <h2>Three people, one story</h2>
          <p className="section-desc">
            Arjun runs the night. Ananya lives the guest side. Riya &amp; Aarav
            close it after. Same beats as reference, retold in own words.
          </p>
          <div className="cast-photos">
            <div className="card photo-card">
              <div className="photo" style={{ background: "linear-gradient(135deg,#1D4ED8,#0B1B4D)" }}>
                <Image
                  src="/photographer.png"
                  alt="Arjun shooting a wedding"
                  fill
                  sizes="(max-width: 800px) 100vw, 400px"
                  style={{ objectFit: "cover" }}
                />
                <span className="photo-shade" />
                <div className="photo-overlay">
                  <div className="photo-overlay-name">Arjun</div>
                </div>
              </div>
              <div className="photo-body">
                <p>Shoots the night, delivers by morning. No admin after.</p>
              </div>
            </div>
            <div className="card photo-card">
              <div className="photo" style={{ background: "linear-gradient(135deg,#123322,#0A1A12)" }}>
                <Image
                  src="/weddingcouple.png"
                  alt="Riya and Aarav, the wedding couple"
                  fill
                  sizes="(max-width: 800px) 100vw, 400px"
                  style={{ objectFit: "cover" }}
                />
                <span className="photo-shade" />
                <div className="photo-overlay">
                  <div className="photo-overlay-name">Riya &amp; Aarav</div>
                </div>
              </div>
              <div className="photo-body">
                <p>Watch the film on TV, heart 40 album picks, done.</p>
              </div>
            </div>
            <div className="card photo-card">
              <div className="photo" style={{ background: "linear-gradient(135deg,#23272D,#0D0F12)" }}>
                <Image
                  src="/guest.png"
                  alt="Ananya the wedding guest"
                  fill
                  sizes="(max-width: 800px) 100vw, 400px"
                  style={{ objectFit: "cover" }}
                />
                <span className="photo-shade" />
                <div className="photo-overlay">
                  <div className="photo-overlay-name">Ananya</div>
                </div>
              </div>
              <div className="photo-body">
                <p>One selfie at the door. Only her photos, before she&apos;s home.</p>
              </div>
            </div>
          </div>
          <div className="card problem reveal">
            <div className="role">The one problem</div>
            <h3 style={{ color: "#fff", margin: "8px 0 6px" }}>
              6,000 frames. 142 guests. Weeks of waiting.
            </h3>
            <p style={{ color: "#B8BDC4", margin: 0 }}>
              Getting every guest only their photos, fast and studio-branded —
              without the photographer drowning in admin. SLAYO exists to kill
              that gap.
            </p>
          </div>
          <div className="study-note">
            For college: names, times and flow reused as facts for analysis.
            Marketing copy paraphrased. No original photos/logos reused.
          </div>
        </section>

        <div className="journey reveal" id="journey">
          <svg
            className="string-svg"
            viewBox="0 0 100 1200"
            preserveAspectRatio="none"
            aria-hidden="true"
          >
            <path
              id="trackPath"
              d="M 50 0 C 85 80, 15 140, 50 220 S 85 360, 50 440 S 15 580, 50 660 S 85 800, 50 880 S 15 1020, 50 1100 S 65 1170, 50 1200"
            />
            <path
              id="fillPath"
              d="M 50 0 C 85 80, 15 140, 50 220 S 85 360, 50 440 S 15 580, 50 660 S 85 800, 50 880 S 15 1020, 50 1100 S 65 1170, 50 1200"
            />
          </svg>
          <div className="string-tip" id="stringTip" />

          <div className="journey-act" id="act1">
            ACT I • SETUP
          </div>

          <div className="jstep">
            <div className="jstep-dot">01</div>
            <div className="card">
              <div className="ch-when">01 • 2 weeks before • Arjun</div>
              <div className="ch-title">Create event, get QR</div>
              <p className="ch-desc">
                Arjun creates Riya &amp; Aarav wedding: 21 Nov 2026, Udaipur,
                branding + face search on.
              </p>
              <div className="mock">
                <b>Mock</b>Event → QR poster ready to print
              </div>
            </div>
          </div>

          <div className="jstep">
            <div className="jstep-dot">02</div>
            <div className="card">
              <div className="ch-when">02 • 5:30 PM • Arjun</div>
              <div className="ch-title">QR at the door</div>
              <p className="ch-desc">
                Standee at entrance + table cards. Scan, selfie, WhatsApp — no
                install.
              </p>
              <div className="mock">
                <b>Mock</b>Lake Pichola Lawns • Scan for your photos
              </div>
            </div>
          </div>

          <div className="jstep">
            <div className="jstep-dot">03</div>
            <div className="card">
              <div className="ch-when">03 • 6:20 PM • Ananya • 142 in</div>
              <div className="ch-title">One selfie to join</div>
              <p className="ch-desc">
                Ananya adds name, WhatsApp, selfie. That face key finds her all
                night.
              </p>
              <div className="mock">
                <b>Mock</b>Face saved → We&apos;ll ping you
              </div>
            </div>
          </div>

          <div className="journey-act" id="act2">
            ACT II • WEDDING NIGHT
          </div>

          <div className="jstep">
            <div className="jstep-dot">04</div>
            <div
              className="card"
              style={{
                background: "var(--ink)",
                color: "#EDEFF2",
                borderColor: "var(--ink)",
              }}
            >
              <div className="ch-when" style={{ color: "#8AB4FF" }}>
                04 • 7:42 PM • Arjun • Live 1,248
              </div>
              <div className="ch-title">Shoot to cloud live</div>
              <p style={{ color: "#B8BDC4" }}>
                Beam sends frames over Wi-Fi as he shoots. No card reader at
                back of hall.
              </p>
              <div>
                <span className="tag">Beam</span>
                <span className="tag">Wi-Fi / FTP</span>
              </div>
            </div>
          </div>

          <div className="jstep">
            <div className="jstep-dot">05</div>
            <div className="card">
              <div className="ch-when">05 • 7:43 PM • Ananya</div>
              <div className="ch-title">Phone buzzes in a minute</div>
              <p className="ch-desc">
                WhatsApp: 12 photos ready. Only her photos, studio-branded
                gallery link.
              </p>
              <div className="mock">
                <b>Mock</b>Aura Studios now • 12 photos ready ✨
              </div>
            </div>
          </div>

          <div className="jstep">
            <div className="jstep-dot">06</div>
            <div className="card">
              <div className="ch-when">06 • 11:10 PM • Ananya</div>
              <div className="ch-title">Reel before home</div>
              <p className="ch-desc">
                Beat-synced personal reel. Small studio mark drives shares and
                tags.
              </p>
              <div className="mock">
                <b>Mock</b>For Ananya • 2.3k views example
              </div>
            </div>
          </div>

          <div className="jstep">
            <div className="jstep-dot">07</div>
            <div className="card">
              <div className="ch-when">07 • 12:40 AM • Arjun</div>
              <div className="ch-title">6,412 to 618 by 1 AM</div>
              <p className="ch-desc">
                Offline cull on laptop: group bursts, flag blinks, apply style,
                publish family set.
              </p>
              <div className="mock">
                <b>Mock</b>Culled • Edited • Published
              </div>
            </div>
          </div>

          <div className="journey-act" id="act3">
            ACT III • DAYS AFTER
          </div>

          <div className="jstep">
            <div className="jstep-dot">08</div>
            <div className="card" style={{ padding: 0, overflow: "hidden" }}>
              <div className="visual-block">08 • Family TV premiere</div>
              <div className="body">
                <div className="ch-title">Sunday film on TV</div>
                <p className="ch-desc">
                  Family opens 4K gallery film. Studio name in opening frame.
                </p>
              </div>
            </div>
          </div>

          <div className="jstep">
            <div className="jstep-dot">09</div>
            <div className="card" style={{ padding: 0, overflow: "hidden" }}>
              <div className="visual-block alt">09 • Album picks</div>
              <div className="body">
                <div className="ch-title">Hearts, not spreadsheets</div>
                <p className="ch-desc">
                  Couple hearts 40 favourites. Arjun gets clean list. 38/40
                  example.
                </p>
              </div>
            </div>
          </div>

          <div className="journey-act">ACT IV • WHAT IT LED TO</div>

          <div className="jstep">
            <div className="jstep-dot">10</div>
            <div className="card">
              <div className="ch-when">10 • A month later • Arjun</div>
              <div className="ch-title">Gallery earns again</div>
              <p className="ch-desc">
                Free ends → keep live 1 / 3 / 5 years. Example ₹2,999 for 3
                years, studio keeps markup.
              </p>
              <div className="mock">
                <b>Pricing mock</b>₹1,499 • ₹2,999 • ₹3,999 • UPI/card
              </div>
            </div>
          </div>

          <div className="jstep">
            <div className="jstep-dot">11</div>
            <div className="card" style={{ border: "2px solid var(--accent)" }}>
              <div className="ch-when">11 • Two months later • Ananya → bride</div>
              <div className="ch-title">Guest becomes booking</div>
              <p className="ch-desc">
                Ananya DMs for 14–15 Feb Jaipur ~₹2.5L. Manager drafts quote,
                schedules Thu 11AM. Loop restarts.
              </p>
              <div className="mock">
                <b>Lead mock</b>Date • City • Budget • Quote drafted
              </div>
            </div>
          </div>
        </div>

        <section className="section reveal" id="map">
          <h2>Product map</h2>
          <p className="section-desc">
            Eight products across eleven moments, one account.
          </p>
          <div className="map-grid">
            <div className="card">
              <b>Gallery</b>
              <br />
              <span style={{ color: "var(--muted)" }}>
                Ch 01/02/03/05 — events, QR, selfie, WhatsApp
              </span>
            </div>
            <div className="card">
              <b>Beam</b>
              <br />
              <span style={{ color: "var(--muted)" }}>
                Ch 04 — camera-to-cloud
              </span>
            </div>
            <div className="card">
              <b>ReelIt</b>
              <br />
              <span style={{ color: "var(--muted)" }}>
                Ch 06 — branded guest reels
              </span>
            </div>
            <div className="card">
              <b>Culling + Edit</b>
              <br />
              <span style={{ color: "var(--muted)" }}>
                Ch 07 — offline keepers
              </span>
            </div>
            <div className="card">
              <b>TV + Selection</b>
              <br />
              <span style={{ color: "var(--muted)" }}>
                Ch 08/09 — film + album picks
              </span>
            </div>
            <div className="card">
              <b>Selling + Manager</b>
              <br />
              <span style={{ color: "var(--muted)" }}>
                Ch 10/11 — renewals + leads
              </span>
            </div>
          </div>
        </section>

        <section className="section reveal" id="faq">
          <h2>Questions</h2>
          <details open>
            <summary>Do guests install anything?</summary>
            <p>No. QR/link + browser selfie + WhatsApp link.</p>
          </details>
          <details>
            <summary>How fast do guests get photos?</summary>
            <p>As uploaded. Live upload notifies instantly.</p>
          </details>
          <details>
            <summary>Do originals leave the laptop?</summary>
            <p>No. Cull offline, publish only picks.</p>
          </details>
          <details>
            <summary>Is branding included?</summary>
            <p>Yes — gallery, photos, reels, TV carry studio name.</p>
          </details>
          <details>
            <summary>Single product or bundle?</summary>
            <p>Both. Each works solo, bundle is one subscription.</p>
          </details>
        </section>

        <section className="cta reveal" id="cta">
          <h2>Your next wedding, start to finish</h2>
          <p>Create event, print QR, shoot. 30 days free • no card.</p>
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
              Start free
            </Link>
          </div>
          <p style={{ fontSize: 12, marginTop: 14 }}>
            College study rebuild — inspired by FotoOwl flow, all copy/visuals
            original. Not affiliated.
          </p>
        </section>
      </div>

      <Footer />
      <JourneyScript />
    </>
  );
}
