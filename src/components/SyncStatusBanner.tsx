import { AlertTriangle, CheckCircle2, CloudOff, RefreshCw } from "lucide-react";
import type { SyncState } from "../types/models";

interface SyncStatusBannerProps {
  syncState: SyncState;
  errorMessage?: string | null;
  onRetry?: () => void;
  compact?: boolean;
}

export function SyncStatusBadge({ syncState }: { syncState: SyncState }) {
  if (syncState.status === "LIVE") {
    return (
      <span className="badge badge-emerald" title={syncState.detail}>
        <CheckCircle2 size={13} />
        Live
      </span>
    );
  }
  if (syncState.status === "SYNCING" || syncState.status === "LOADING") {
    return (
      <span className="badge badge-indigo" title={syncState.detail}>
        <RefreshCw size={13} />
        Sync
      </span>
    );
  }
  if (syncState.status === "OFFLINE_CACHE") {
    return (
      <span className="badge badge-amber" title={syncState.detail}>
        <CloudOff size={13} />
        Offline
      </span>
    );
  }
  return (
    <span className="badge badge-red" title={syncState.detail}>
      <AlertTriangle size={13} />
      Gangguan
    </span>
  );
}

export function SyncStatusBanner({
  syncState,
  errorMessage,
  onRetry,
  compact = false,
}: SyncStatusBannerProps) {
  if (!errorMessage && syncState.status === "LIVE" && compact) return null;

  if (errorMessage || syncState.status === "ERROR") {
    return (
      <div className="banner banner-red">
        <div className="row-gap">
          <AlertTriangle size={17} />
          <div>
            <strong>Koneksi Firestore terganggu</strong>
            <div style={{ fontSize: 12 }}>{errorMessage || syncState.detail}</div>
          </div>
        </div>
        {onRetry && (
          <button type="button" className="btn btn-sm btn-danger" onClick={onRetry}>
            <RefreshCw size={14} />
            Coba Lagi
          </button>
        )}
      </div>
    );
  }

  if (syncState.status === "OFFLINE_CACHE") {
    return (
      <div className="banner banner-amber">
        <div className="row-gap">
          <CloudOff size={17} />
          <span style={{ fontSize: 12.5 }}>{syncState.detail}</span>
        </div>
      </div>
    );
  }

  return null;
}
