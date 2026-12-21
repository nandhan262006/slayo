import Link from "next/link";

type Props = {
  href?: string;
  inDark?: boolean;
  className?: string;
};

export function SiteMark({ href = "/", inDark = false, className = "" }: Props) {
  const inner = (
    <span
      className={`flex items-center gap-2 ${className}`}
      aria-label="SLAYO"
    >
      <span
        className="inline-block h-2 w-2 rounded-full"
        style={{ background: inDark ? "#efece6" : "var(--accent)" }}
      />
      <span
        className="t-ink text-[13px] font-bold uppercase"
        style={{ fontFamily: "var(--sans)", letterSpacing: "0.22em" }}
      >
        Slayo
      </span>
    </span>
  );

  return href ? (
    <Link href={href} className="shrink-0">
      {inner}
    </Link>
  ) : (
    inner
  );
}
