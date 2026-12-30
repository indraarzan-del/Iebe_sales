import {
  ClipboardCheck,
  History,
  LogOut,
  Moon,
  Receipt,
  Sun,
} from "lucide-react";
import { useEffect, useMemo, useState } from "react";
import type {
  ArticleMaster,
  DailySaleEntry,
  InventoryOpnameRecord,
  StoreOutlet,
  SyncState,
  ThemeMode,
} from "../../types/models";
import { SyncStatusBadge } from "../SyncStatusBanner";
import { SpgInputSalesTab } from "./SpgInputSalesTab";
import { SpgOpnameTab } from "./SpgOpnameTab";
import { SpgTodayHistoryTab } from "./SpgTodayHistoryTab";

export type SpgMobileTabId = "SALES" | "OPNAME" | "HISTORY";

interface SpgMobileShellProps {
  ownerUid: string;
  userEmail: string;
  displayName: string;
  stores: StoreOutlet[];
  articles: ArticleMaster[];
  dailySales: DailySaleEntry[];
  opnames: InventoryOpnameRecord[];
  syncState: SyncState;
  syncError: string | null;
  theme: ThemeMode;
  onToggleTheme: () => void;
  onRetrySync: () => void;
  onSignOut: () => void;
  onArticleAdded: (article: ArticleMaster) => void;
  onOpnameAdded: (record: InventoryOpnameRecord) => void;
  onNotify: (msg: string, kind?: "success" | "error") => void;
  toasts: Array<{ id: number; text: string; kind: "success" | "error" }>;
}

export function SpgMobileShell({
  ownerUid,
  userEmail,
  displayName,
  stores,
  articles,
  dailySales,
  opnames,
  syncState,
  syncError,
  theme,
  onToggleTheme,
  onRetrySync,
  onSignOut,
  onArticleAdded,
  onOpnameAdded,
  onNotify,
  toasts,
}: SpgMobileShellProps) {
  const [activeTab, setActiveTab] = useState<SpgMobileTabId>("SALES");
  const activeStores = useMemo(
    () => stores.filter((s) => s.active && s.id !== "HO" && s.id !== "GUDANG_HO"),
    [stores]
  );
  const [selectedStoreId, setSelectedStoreId] = useState<string>("");

  useEffect(() => {
    if (activeStores.length === 0) return;
    if (!selectedStoreId || !activeStores.some((s) => s.id === selectedStoreId)) {
      setSelectedStoreId(activeStores[0].id);
    }
  }, [activeStores, selectedStoreId]);

  const activeStore = useMemo(
    () => activeStores.find((s) => s.id === selectedStoreId) ?? activeStores[0] ?? null,
    [activeStores, selectedStoreId]
  );

  const tabTitle =
    activeTab === "SALES"
      ? "Input Sales"
      : activeTab === "OPNAME"
      ? "Stok Opname"
      : "Riwayat Hari Ini";

  return (
    <div className="spg-mobile-shell" data-role="SPG">
      {/* Compact Mobile-First Header */}
      <header className="spg-mobile-header">
        <div className="spg-mobile-brand">
          <div className="brand-mark brand-mark-sm">
            <img src="./icons/iebe-logo.png" alt="Logo ie-be" />
          </div>
          <div style={{ minWidth: 0, flex: 1 }}>
            <div className="spg-mobile-title">{tabTitle}</div>
            <div className="spg-mobile-subtitle">
              {activeStore ? activeStore.name : userEmail}
            </div>
          </div>
        </div>

        <div className="spg-mobile-header-actions">
          <div className="topbar-sync-slot">
            <SyncStatusBadge syncState={syncState} />
          </div>
          <button
            type="button"
            className="btn-icon spg-noselect"
            onClick={onToggleTheme}
            aria-label="Ubah tema"
          >
            {theme === "dark" ? <Sun size={18} /> : <Moon size={18} />}
          </button>
          <button
            type="button"
            className="btn-icon spg-noselect"
            onClick={onSignOut}
            aria-label="Keluar akun"
          >
            <LogOut size={18} />
          </button>
        </div>
      </header>

      {/* Main Mobile Content Area */}
      <main className="spg-mobile-main">
        {syncError && (
          <div className="banner banner-red spg-inline-banner">
            <span>{syncError}</span>
          </div>
        )}

        {activeStores.length > 1 && (
          <div className="spg-store-bar">
            <label className="spg-store-bar-label" htmlFor="spg-store-select">
              Toko Aktif:
            </label>
            <select
              id="spg-store-select"
              className="select spg-store-select"
              value={activeStore?.id || ""}
              onChange={(e) => setSelectedStoreId(e.target.value)}
            >
              {activeStores.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}
                </option>
              ))}
            </select>
          </div>
        )}

        {activeStores.length === 0 && (
          <div className="banner banner-amber spg-inline-banner">
            Belum ada toko yang ditetapkan ke akun <strong>{userEmail}</strong>. Hubungi Admin/Owner.
          </div>
        )}

        {activeTab === "SALES" && (
          <SpgInputSalesTab
            ownerUid={ownerUid}
            userEmail={userEmail}
            displayName={displayName}
            activeStore={activeStore}
            articles={articles}
            onArticleAdded={onArticleAdded}
            onNotify={onNotify}
          />
        )}

        {activeTab === "OPNAME" && (
          <SpgOpnameTab
            ownerUid={ownerUid}
            userEmail={userEmail}
            activeStore={activeStore}
            articles={articles}
            onArticleAdded={onArticleAdded}
            onOpnameAdded={onOpnameAdded}
            onNotify={onNotify}
          />
        )}

        {activeTab === "HISTORY" && (
          <SpgTodayHistoryTab
            userEmail={userEmail}
            activeStoreId={activeStore?.id || ""}
            dailySales={dailySales}
            opnames={opnames}
            onRetrySync={onRetrySync}
          />
        )}
      </main>

      {/* Fixed 3-Tab Bottom Navigation (Strictly for role === SPG) */}
      <nav className="spg-bottom-nav" aria-label="Navigasi Mobile SPG">
        <button
          type="button"
          className={`spg-bottom-btn spg-noselect ${activeTab === "SALES" ? "active" : ""}`}
          onClick={() => setActiveTab("SALES")}
        >
          <Receipt size={20} />
          <span>Input Sales</span>
        </button>
        <button
          type="button"
          className={`spg-bottom-btn spg-noselect ${activeTab === "OPNAME" ? "active" : ""}`}
          onClick={() => setActiveTab("OPNAME")}
        >
          <ClipboardCheck size={20} />
          <span>Stok Opname</span>
        </button>
        <button
          type="button"
          className={`spg-bottom-btn spg-noselect ${activeTab === "HISTORY" ? "active" : ""}`}
          onClick={() => setActiveTab("HISTORY")}
        >
          <History size={20} />
          <span>Riwayat Hari Ini</span>
        </button>
      </nav>

      {/* Toasts */}
      <div className="toast-container spg-toast-pos" aria-live="polite">
        {toasts.map((t) => (
          <div key={t.id} className={`toast-item ${t.kind}`}>
            {t.text}
          </div>
        ))}
      </div>
    </div>
  );
}
