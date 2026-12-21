import type { Metadata } from "next";

import Topbar from "../components/Topbar";
import Footer from "../components/Footer";
import Reveal from "../components/Reveal";
import FaqList from "./FaqList";

export const metadata: Metadata = {
  title: "FAQ — SLAYO",
  description:
    "How guests join, how fast photos land, what happens offline, billing and tech — answered.",
};

export default function Faq() {
  return (
    <>
      <Topbar />
      <main className="wrap">
        <section className="page-hero reveal">
          <div className="kicker">FAQ • ANSWERED PLAINLY</div>
          <h1 className="page-h1">Questions.</h1>
          <p className="sub">
            The short versions. Filter by what you care about.
          </p>
        </section>
        <section className="reveal" style={{ paddingBottom: 48 }}>
          <FaqList />
        </section>
      </main>
      <Footer />
      <Reveal />
    </>
  );
}
