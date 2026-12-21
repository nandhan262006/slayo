import Link from "next/link";

export default function Topbar() {
  return (
    <div className="topbar">
      <div className="wrap topbar-in">
        <Link className="logo" href="/">
          <span className="logo-mark">S</span> SLAYO
        </Link>
        <div className="nav">
          <Link href="/products">Products</Link>
          <Link href="/pricing">Pricing</Link>
          <Link href="/faq">FAQ</Link>
          <Link href="/login">Studio login</Link>
        </div>
        <div style={{ display: "flex", gap: 8, alignItems: "center" }}>
          <Link className="btn btn-secondary" href="/login">
            Sign in
          </Link>
          <Link className="btn btn-primary" href="/pricing">
            Start free
          </Link>
        </div>
      </div>
    </div>
  );
}
