"use client";

import { useEffect } from "react";

export default function JourneyScript() {
  useEffect(() => {
    const bar = document.getElementById("progress");
    const io = new IntersectionObserver(
      (es) =>
        es.forEach((e) => {
          if (e.isIntersecting) e.target.classList.add("in");
        }),
      { threshold: 0.12 }
    );
    document.querySelectorAll(".reveal").forEach((el) => io.observe(el));

    const journey = document.getElementById("journey");
    const fillPath = document.getElementById("fillPath") as SVGPathElement | null;
    const tip = document.getElementById("stringTip");
    const steps = Array.from(document.querySelectorAll<HTMLElement>(".jstep"));
    steps.forEach((s, i) => s.classList.add(i % 2 === 0 ? "left" : "right"));

    let pathLen = 0;
    function initPath() {
      if (fillPath) {
        pathLen = fillPath.getTotalLength();
        fillPath.style.strokeDasharray = String(pathLen);
        fillPath.style.strokeDashoffset = String(pathLen);
      }
    }
    initPath();
    window.addEventListener("resize", initPath);

    function onScroll() {
      const h = document.documentElement;
      const p = ((h.scrollTop / (h.scrollHeight - h.clientHeight)) * 100) || 0;
      if (bar) bar.style.width = p + "%";
      if (!journey || !fillPath) return;

      const r = journey.getBoundingClientRect();
      const total = r.height - window.innerHeight * 0.4;
      const scrolled = Math.min(
        Math.max(-r.top + window.innerHeight * 0.55, 0),
        total
      );
      const prog = total > 0 ? scrolled / total : 0;
      fillPath.style.strokeDashoffset = String(pathLen * (1 - prog));

      try {
        const pt = fillPath.getPointAtLength(prog * pathLen);
        const svg = journey
          .querySelector(".string-svg")!
          .getBoundingClientRect();
        const jr = journey.getBoundingClientRect();
        const x = svg.left - jr.left + (pt.x / 100) * svg.width;
        const y = svg.top - jr.top + (pt.y / 1200) * svg.height;
        tip!.style.transform = `translate(${x}px,${y}px)`;
        tip!.style.left = "0";
        tip!.style.top = "0";
      } catch {}

      let activeIdx = -1;
      steps.forEach((s, i) => {
        const sr = s.getBoundingClientRect();
        if (sr.top < window.innerHeight * 0.62) activeIdx = i;
      });
      steps.forEach((s, i) => {
        s.classList.toggle("active", i === activeIdx);
        s.classList.toggle("done", i < activeIdx);
      });
    }

    window.addEventListener("scroll", onScroll, { passive: true });
    onScroll();

    return () => {
      window.removeEventListener("scroll", onScroll);
      window.removeEventListener("resize", initPath);
      io.disconnect();
    };
  }, []);

  return null;
}
