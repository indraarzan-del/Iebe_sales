import { Download, LogIn, ShieldCheck } from "lucide-react";

interface AuthScreenProps {
  loading: boolean;
  errorMessage: string | null;
  onSignIn: () => void;
  canInstallPwa: boolean;
  onInstallPwa: () => void;
}

export function AuthScreen({
  loading,
  errorMessage,
  onSignIn,
  canInstallPwa,
  onInstallPwa,
}: AuthScreenProps) {
  return (
    <div className="auth-page">
      <div className="auth-card">
        <div className="row-gap">
          <div className="brand-mark brand-mark-lg">
            <img src="./icons/iebe-logo.png" alt="Logo ie-be" />
          </div>
          <div>
            <h1 style={{ margin: 0, fontSize: 22, fontWeight: 800 }}>IE-BE Sales Web</h1>
            <div className="muted" style={{ fontSize: 13 }}>
              KasirKu Multi-Cabang & Operasional Gudang · Firestore Live
            </div>
          </div>
        </div>

        <div className="card-tint" style={{ fontSize: 13 }}>
          <div className="row-gap" style={{ fontWeight: 700, marginBottom: 6 }}>
            <ShieldCheck size={16} color="var(--emerald)" />
            Akses Tersinkronisasi Web & Android
          </div>
          <div className="muted">
            Masuk menggunakan akun Google yang terdaftar (Owner, SPV, Gudang, atau SPG). Data penjualan,
            stok gudang, surat jalan, dan skema diskon langsung tersinkronisasi real-time.
          </div>
        </div>

        {errorMessage && (
          <div className="banner banner-red" style={{ fontSize: 12.5 }}>
            {errorMessage}
          </div>
        )}

        <button
          type="button"
          className="btn btn-primary"
          style={{ minHeight: 48, fontSize: 15 }}
          disabled={loading}
          onClick={onSignIn}
        >
          <LogIn size={18} />
          {loading ? "Menghubungkan ke Google..." : "Masuk dengan Google"}
        </button>

        {canInstallPwa && (
          <button type="button" className="btn btn-soft-emerald" onClick={onInstallPwa}>
            <Download size={16} />
            Install Aplikasi (PWA) ke Perangkat
          </button>
        )}

        <div className="faint" style={{ fontSize: 11.5, textAlign: "center" }}>
          Dapat diakses di browser desktop, tablet, maupun HP tanpa instalasi wajib.
        </div>
      </div>
    </div>
  );
}
