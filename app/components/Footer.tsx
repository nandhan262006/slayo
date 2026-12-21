import Link from "next/link";

export default function Footer() {
  return (
    <footer>
      <div className="wrap footer-grid">
        <div>
          <div className="logo">
            <span className="logo-mark">S</span> SLAYO
          </div>
          <p className="footer-tag">
            One wedding. Every photo delivered. Built for Indian wedding
            studios, from QR scan to next booking.
          </p>
        </div>
        <div>
          <h4>Products</h4>
          <Link href="/products">Gallery</Link>
          <Link href="/products">Beam</Link>
          <Link href="/products">ReelIt</Link>
          <Link href="/products">Culling + Edit</Link>
        </div>
        <div>
          <h4>Company</h4>
          <Link href="/pricing">Pricing</Link>
          <Link href="/faq">FAQ</Link>
          <a href="mailto:hello@slayo.example">Contact</a>
        </div>
        <div>
          <h4>Study project</h4>
          <p className="footer-note">
            College study rebuild — facts reused for analysis, all copy and
            visuals original. Not affiliated with any product.
          </p>
        </div>
      </div>
      <div className="wrap footer-base">© 2026 SLAYO study project</div>
    </footer>
  );
}
