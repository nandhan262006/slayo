import Topbar from "../components/Topbar";
import Footer from "../components/Footer";
import AuthForm from "../components/AuthForm";

export const metadata = {
  title: "Studio login — SLAYO",
  description: "Sign in or create your studio account.",
};

type Props = { searchParams: Promise<{ error?: string }> };

export default async function LoginPage({ searchParams }: Props) {
  const { error } = await searchParams;

  return (
    <>
      <Topbar />
      <div className="wrap">
        <div className="auth-wrap">
          <div className="auth-head">
            <div className="kicker">STUDIO ACCESS</div>
            <h1 className="page-h1">Your studio, signed in.</h1>
            <p className="sub">
              One account across Gallery, Beam, ReelIt and every other SLAYO
              product.
            </p>
          </div>
          <AuthForm initialError={error} />
        </div>
      </div>
      <Footer />
    </>
  );
}
