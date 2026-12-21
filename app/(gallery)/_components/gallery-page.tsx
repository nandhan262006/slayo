import type { CSSProperties } from "react";
import Link from "next/link";

import {
  templateStyle,
  type Template,
} from "../../lib/gallery-templates";
import type { Photo } from "../../lib/gallery-types";
import { GalleryView } from "./gallery-view";
import { SiteMark } from "./site-mark";

type Props = {
  slug: string;
  title: string;
  client: string;
  createdAt: string;
  photoCount: number;
  hasPassword: boolean;
  initialPhotos?: Photo[];
  template: Template;
  variant?: "site" | "client";
};

export function GalleryPageShell({
  slug,
  title,
  client,
  createdAt,
  photoCount,
  hasPassword,
  initialPhotos,
  template,
  variant = "site",
}: Props) {
  const clientMode = variant === "client";

  return (
    <div
      className="t-bg flex min-h-screen flex-col"
      style={
        {
          ...templateStyle(template.vars),
          "--radius": template.radius,
        } as CSSProperties
      }
    >
      <header className="mx-auto flex w-full max-w-6xl items-center justify-between px-fluid py-fluid-sm">
        {clientMode ? (
          <span className="t-soft label">Private delivery</span>
        ) : (
          <Link href="/studio" className="t-soft label transition-colors">
            ← Studio
          </Link>
        )}
        <SiteMark inDark={template.vars.bg === "#131210"} />
      </header>

      <main className="t-bg mx-auto w-full max-w-6xl flex-1 px-fluid pb-fluid-md">
        <GalleryView
          slug={slug}
          title={title}
          client={client}
          createdAt={createdAt}
          photoCount={photoCount}
          hasPassword={hasPassword}
          initialPhotos={initialPhotos}
          template={template}
        />
      </main>

      <footer className="mx-auto flex w-full max-w-6xl items-center justify-between px-fluid py-fluid-sm safe-bottom">
        <span className="t-soft fluid-small">
          © {new Date().getFullYear()} SLAYO
        </span>
        <span className="t-soft label">{template.name}</span>
      </footer>
    </div>
  );
}
