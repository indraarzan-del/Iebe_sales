import { LogOut, RefreshCw, ShieldAlert } from "lucide-react";

interface AccessDeniedScreenProps {
  userEmail: string;
  reason?: string;
  onRetry: () => void;
  onSignOut: () => void;
}

export function AccessDeniedScreen({
  userEmail,
  reason,
  onRetry,
  onSignOut,
}: AccessDeniedScreenProps) {
  return (
    <div className="auth-page">
      <div className="auth-card">
        <div className="row-gap">
          <div
            style={{
              width: 44,
              height: 44,
              borderRadius: 12,
              background: "var(--red-soft)",
              color: "var(--red)",
              display: "grid",
              placeItems: "center",
            }}
          >
            <ShieldAlert size={22} />
          </div>
          <div>
            <h2 style={{ margin: 0, fontSize: 18 }}>Akses Belum Diizinkan</h2>
            <div className="muted" style={{ fontSize: 12.5 }}>
              {userEmail || "Akun tidak dikenal"}
            </div>
          </div>
        </div>

        <div className="banner banner-amber" style={{ fontSize: 13 }}>
          {reason || "Email Google ini belum ditambahkan oleh Owner di menu Pengaturan Akses Tim."}
        </div>

        <div className="row-gap" style={{ justifyContent: "flex-end" }}>
          <button type="button" className="btn" onClick={onRetry}>
            <RefreshCw size={15} />
            Periksa Ulang
          </button>
          <button type="button" className="btn btn-soft-danger" onClick={onSignOut}>
            <LogOut size={15} />
            Keluar / Ganti Akun
          </button>
        </div>
      </div>
    </div>
  );
}
