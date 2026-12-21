import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "SLAYO — How it works",
  description:
    "Follow photographer Arjun, guest Ananya, and couple Riya & Aarav from QR scan to album and next booking.",
};

export default function RootLayout({
  children,
}: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="en">
      <body>{children}</body>
    </html>
  );
}
