import type { ReactNode } from "react";
import {
  Inter,
  Fraunces,
  Cormorant_Garamond,
  Space_Grotesk,
} from "next/font/google";
import "./gallery.css";

const inter = Inter({
  subsets: ["latin"],
  variable: "--font-inter",
  display: "swap",
});

const fraunces = Fraunces({
  subsets: ["latin"],
  variable: "--font-fraunces",
  display: "swap",
});

const cormorant = Cormorant_Garamond({
  subsets: ["latin"],
  weight: ["400", "500", "600"],
  variable: "--font-cormorant",
  display: "swap",
});

const space = Space_Grotesk({
  subsets: ["latin"],
  variable: "--font-space",
  display: "swap",
});

export default function GalleryLayout({ children }: { children: ReactNode }) {
  return (
    <div
      className={`${inter.variable} ${fraunces.variable} ${cormorant.variable} ${space.variable} gallery-scope min-h-screen`}
    >
      {children}
    </div>
  );
}
