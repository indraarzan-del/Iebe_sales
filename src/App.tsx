import {
  getRedirectResult,
  onAuthStateChanged,
  signInWithPopup,
  signInWithRedirect,
  signOut,
  type User,
} from "firebase/auth";
import {
  BarChart3,
  Database,
  Download,
  FileSpreadsheet,
  Home,
  LayoutDashboard,
  LogOut,
  Menu,
  Moon,
  Package,
  Receipt,
  RefreshCw,
  Settings,
  Sun,
  Warehouse,
  X,
} from "lucide-react";
import { Component, type ReactNode, useCallback, useEffect, useMemo, useState } from "react";
import { AccessDeniedScreen } from "./components/AccessDeniedScreen";
import { AuthScreen } from "./components/AuthScreen";
import { DiscountConfigModal } from "./components/DiscountConfigModal";
import { SettingsModal } from "./components/SettingsModal";
import { StockMovementModal, type StockModalConfig } from "./components/StockMovementModal";
import { StoreManagementModal } from "./components/StoreManagementModal";
import { SyncStatusBadge, SyncStatusBanner } from "./components/SyncStatusBanner";
import { FIREBASE_CONFIG, firebaseAuth, googleProvider } from "./firebase/config";
import { AnalyticsPage } from "./pages/AnalyticsPage";
import { ArticlesPage } from "./pages/ArticlesPage";
import { DailySalesPage } from "./pages/DailySalesPage";
import { DashboardPage } from "./pages/DashboardPage";
import { GudangHomePage } from "./pages/GudangHomePage";
import { InventoryPage } from "./pages/InventoryPage";
import { SheetPage } from "./pages/SheetPage";
import { SpgHomePage } from "./pages/SpgHomePage";
import {
  subscribeArticles,
  type ArticleSyncMode,
} from "./services/articleRepository";
import {
  subscribeInventoryOpnames,
  type InventorySyncMode,
} from "./services/inventoryRepository";
import {
  approveOrRejectReturn,
  confirmOrRejectShipmentReceipt,
  resolveWorkspace,
  subscribeDailySales,
  subscribeDiscountSchemes,
  subscribeProfile,
  subscribeStockMovements,
  subscribeStores,
} from "./services/kasirRepository";
import { mergeStoresWithAddressCache } from "./services/storeAddressService";
import {
  SPG_LOCKED_YEAR,
  type ArticleMaster,
  type ChannelFilter,
  type DailySaleEntry,
  type DiscountScheme,
  type InventoryOpnameRecord,
  type KasirTab,
  type MovementStatus,
  type SalesChannel,
  type StockMovement,
  type StoreOutlet,
  type SyncState,
  type ThemeMode,
  type UserProfile,
  type WorkspaceSession,
} from "./types/models";
import { buildMonthlyRowsFromDailyEntries } from "./utils/formatters";
import { listConfiguredSpgEmails, resolveSpgAssignedStores } from "./utils/spgScope";

interface BeforeInstallPromptEvent extends Event {
  prompt: () => Promise<void>;
  userChoice: Promise<{ outcome: "accepted" | "dismissed" }>;
}

class ErrorBoundary extends Component<{ children: ReactNode }, { hasError: boolean; message: string }> {
  constructor(props: { children: ReactNode }) {
    super(props);
    this.state = { hasError: false, message: "" };
  }
  static getDerivedStateFromError(error: unknown) {
    return {
      hasError: true,
      message: error instanceof Error ? error.message : "Terjadi kesalahan tampilan.",
    };
  }
  render() {
    if (this.state.hasError) {
      return (
        <div className="auth-page">
          <div className="auth-card">
            <h2 style={{ margin: 0 }}>Terjadi Kesalahan</h2>
            <div className="banner banner-red">{this.state.message}</div>
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => window.location.reload()}
            >
              Muat Ulang Halaman
            </button>
          </div>
        </div>
      );
    }
    return this.props.children;
  }
}

interface ToastMessage {
  id: number;
  text: string;
  kind: "success" | "error";
}

function AuthenticatedWorkspace({
  user,
  theme,
  onToggleTheme,
  canInstallPwa,
  onInstallPwa,
  onSignOut,
}: {
  user: User;
  theme: ThemeMode;
  onToggleTheme: () => void;
  canInstallPwa: boolean;
  onInstallPwa: () => void;
  onSignOut: () => void;
}) {
  const [session, setSession] = useState<WorkspaceSession | null>(null);
  const [resolving, setResolving] = useState(true);
  const [retryCounter, setRetryCounter] = useState(0);

  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [stores, setStores] = useState<StoreOutlet[]>([]);
  const [dailySales, setDailySales] = useState<DailySaleEntry[]>([]);
  const [stockMovements, setStockMovements] = useState<StockMovement[]>([]);
  const [discountSchemes, setDiscountSchemes] = useState<DiscountScheme[]>([]);
  const [articles, setArticles] = useState<ArticleMaster[]>([]);
  const [articleSyncMode, setArticleSyncMode] = useState<ArticleSyncMode>("CACHE");
  const [articleSyncDetail, setArticleSyncDetail] = useState("Memuat database artikel...");
  const [opnames, setOpnames] = useState<InventoryOpnameRecord[]>([]);
  const [opnameSyncMode, setOpnameSyncMode] = useState<InventorySyncMode>("CACHE");
  const [opnameSyncDetail, setOpnameSyncDetail] = useState("Memuat riwayat stock opname...");
  const [syncState, setSyncState] = useState<SyncState>({
    status: "LOADING",
    detail: "Menghubungkan ke Firestore...",
  });
  const [syncError, setSyncError] = useState<string | null>(null);

  const [activeTab, setActiveTab] = useState<KasirTab>("DASHBOARD");
  const [previewMode, setPreviewMode] = useState<"OWNER" | "SPG" | "GUDANG">("OWNER");
  const [previewSpgEmail, setPreviewSpgEmail] = useState<string>("");
  const [selectedYear, setSelectedYear] = useState<number>(SPG_LOCKED_YEAR);
  const [channelFilter, setChannelFilter] = useState<ChannelFilter>("ALL");
  const [preselectedStoreId, setPreselectedStoreId] = useState<string | null>(null);

  const [stockModalConfig, setStockModalConfig] = useState<StockModalConfig | null>(null);
  const [discountModalOpen, setDiscountModalOpen] = useState(false);
  const [storeManagerChannel, setStoreManagerChannel] = useState<SalesChannel | null>(null);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [mobileDrawerOpen, setMobileDrawerOpen] = useState(false);
  const [hideSpgQuickInputFlag, setHideSpgQuickInputFlag] = useState<boolean>(() => {
    try {
      const params = new URLSearchParams(window.location.search);
      const q = params.get("hideSpgQuickInput");
      if (q === "1" || q === "true") return true;
      if (q === "0" || q === "false") return false;
      return localStorage.getItem("iebe_hide_spg_quick_input") === "1";
    } catch {
      return false;
    }
  });
  const [toasts, setToasts] = useState<ToastMessage[]>([]);

  const handleToggleHideSpgQuickInput = useCallback((next: boolean) => {
    setHideSpgQuickInputFlag(next);
    try {
      localStorage.setItem("iebe_hide_spg_quick_input", next ? "1" : "0");
    } catch {
      // ignore storage errors
    }
  }, []);

  const notify = useCallback((text: string, kind: "success" | "error" = "success") => {
    const id = Date.now() + Math.random();
    setToasts((prev) => [...prev.slice(-3), { id, text, kind }]);
    setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 4200);
  }, []);

  useEffect(() => {
    let cancelled = false;
    setResolving(true);
    resolveWorkspace()
      .then((ws) => {
        if (cancelled) return;
        setSession(ws);
        if (ws.role === "GUDANG") setActiveTab("GUDANG_HOME");
        else if (ws.role === "SPG") setActiveTab("SPG_HOME");
        else if (ws.role === "SPV") setActiveTab("SPG_HOME");
        else setActiveTab("DASHBOARD");
      })
      .catch((err) => {
        if (cancelled) return;
        setSession({
          role: "UNAUTHORIZED",
          workspaceOwnerUid: "",
          ownerEmail: "",
          userEmail: user.email ?? "",
          assignedStoreIds: [],
          reason: err instanceof Error ? err.message : "Gagal memverifikasi akses.",
        });
      })
      .finally(() => {
        if (!cancelled) setResolving(false);
      });
    return () => {
      cancelled = true;
    };
  }, [user.uid, user.email, retryCounter]);

  useEffect(() => {
    if (!session || session.role === "UNAUTHORIZED" || !session.workspaceOwnerUid) return;
    const ownerUid = session.workspaceOwnerUid;
    const isGudang = session.role === "GUDANG";
    const assigned = isGudang ? [] : session.assignedStoreIds;
    setSyncError(null);

    const onErr = (err: Error) => {
      setSyncError(err.message || "Gagal sinkronisasi Firestore.");
    };

    const uProfile = subscribeProfile(ownerUid, setProfile, onErr);
    const uStores = subscribeStores(ownerUid, assigned, setStores, onErr);
    const uMovs = subscribeStockMovements(
      ownerUid,
      assigned,
      session.role === "OWNER" || session.role === "SPV" || isGudang || assigned.length === 0,
      setStockMovements,
      setSyncState,
      onErr
    );
    const uSales = isGudang
      ? () => {}
      : subscribeDailySales(
          ownerUid,
          assigned,
          session.role !== "GUDANG",
          setDailySales,
          setSyncState,
          onErr
        );
    const uDiscounts = subscribeDiscountSchemes(ownerUid, setDiscountSchemes, onErr);
    const uArticles = subscribeArticles(ownerUid, (list, mode, detail) => {
      setArticles(list);
      setArticleSyncMode(mode);
      setArticleSyncDetail(detail);
    });
    const uOpnames = subscribeInventoryOpnames(ownerUid, (list, mode, detail) => {
      setOpnames(list);
      setOpnameSyncMode(mode);
      setOpnameSyncDetail(detail);
    });

    return () => {
      uProfile();
      uStores();
      uMovs();
      uSales();
      uDiscounts();
      uArticles();
      uOpnames();
    };
  }, [session, retryCounter]);

  const monthlyRows = useMemo(
    () => buildMonthlyRowsFromDailyEntries(dailySales),
    [dailySales]
  );

  const isSpgView = Boolean(
    session &&
      (session.role === "SPG" ||
        (session.role === "OWNER" && previewMode === "SPG"))
  );
  const hideSpgQuickInput = isSpgView || hideSpgQuickInputFlag;

  const navItems: Array<{ id: KasirTab; label: string; icon: ReactNode }> = useMemo(() => {
    if (!session) return [];
    let items: Array<{ id: KasirTab; label: string; icon: ReactNode }>;
    if (session.role === "GUDANG" || (session.role === "OWNER" && previewMode === "GUDANG")) {
      items = [
        { id: "GUDANG_HOME", label: "Gudang HO", icon: <Warehouse size={18} /> },
        { id: "INVENTORY", label: "Inventori", icon: <Package size={18} /> },
        { id: "ARTICLES", label: "Artikel", icon: <Database size={18} /> },
      ];
    } else if (isSpgView) {
      items = [
        { id: "SPG_HOME", label: "Beranda SPG", icon: <Home size={18} /> },
        { id: "DAILY", label: "Input Jual", icon: <Receipt size={18} /> },
        { id: "INVENTORY", label: "Inventori", icon: <Package size={18} /> },
      ];
    } else if (session.role === "SPV") {
      items = [
        { id: "SPG_HOME", label: "Beranda SPV", icon: <Home size={18} /> },
        { id: "DASHBOARD", label: "Dashboard", icon: <LayoutDashboard size={18} /> },
        { id: "DAILY", label: "Input Jual", icon: <Receipt size={18} /> },
        { id: "GUDANG_HOME", label: "Gudang", icon: <Warehouse size={18} /> },
        { id: "INVENTORY", label: "Inventori", icon: <Package size={18} /> },
        { id: "ARTICLES", label: "Artikel", icon: <Database size={18} /> },
      ];
    } else if (session.role === "OWNER") {
      items = [
        { id: "DASHBOARD", label: "Dashboard", icon: <LayoutDashboard size={18} /> },
        { id: "SHEET", label: "Sheet", icon: <FileSpreadsheet size={18} /> },
        { id: "ANALYTICS", label: "Analitik", icon: <BarChart3 size={18} /> },
        { id: "GUDANG_HOME", label: "Gudang", icon: <Warehouse size={18} /> },
        { id: "INVENTORY", label: "Inventori", icon: <Package size={18} /> },
        { id: "ARTICLES", label: "Artikel", icon: <Database size={18} /> },
        { id: "DAILY", label: "Input Jual", icon: <Receipt size={18} /> },
      ];
    } else {
      // Safe fallback menu if role string is unrecognized/pending
      items = [
        { id: "SPG_HOME", label: "Beranda", icon: <Home size={18} /> },
        { id: "DAILY", label: "Input Jual", icon: <Receipt size={18} /> },
        { id: "INVENTORY", label: "Inventori", icon: <Package size={18} /> },
      ];
    }
    return hideSpgQuickInput ? items.filter((item) => item.id !== "DAILY") : items;
  }, [session, previewMode, isSpgView, hideSpgQuickInput]);

  const configuredSpgEmails = useMemo(
    () => listConfiguredSpgEmails(profile),
    [profile]
  );

  useEffect(() => {
    if (
      session?.role === "OWNER" &&
      previewMode === "SPG" &&
      configuredSpgEmails.length > 0 &&
      (!previewSpgEmail || !configuredSpgEmails.includes(previewSpgEmail))
    ) {
      setPreviewSpgEmail(configuredSpgEmails[0]);
    }
  }, [session?.role, previewMode, configuredSpgEmails, previewSpgEmail]);

  const spgScopedStores = useMemo(
    () =>
      resolveSpgAssignedStores({
        stores,
        session,
        profile,
        userDisplayName: user.displayName || profile?.displayName || "",
        targetSpgEmail:
          session?.role === "OWNER" && previewMode === "SPG"
            ? previewSpgEmail
            : session?.userEmail,
      }),
    [stores, session, profile, user.displayName, previewMode, previewSpgEmail]
  );

  useEffect(() => {
    const isGudangView =
      session?.role === "GUDANG" ||
      (session?.role === "OWNER" && previewMode === "GUDANG");
    const allowHiddenDaily = !isGudangView && activeTab === "DAILY";
    if (
      navItems.length > 0 &&
      !navItems.some((item) => item.id === activeTab) &&
      !allowHiddenDaily
    ) {
      setActiveTab(navItems[0].id);
    }
  }, [navItems, activeTab, session?.role, previewMode]);

  useEffect(() => {
    if (!mobileDrawerOpen) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") setMobileDrawerOpen(false);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [mobileDrawerOpen]);

  if (resolving || !session) {
    return (
      <div className="app-shell">
        <div className="app-main-wrap">
          <header className="app-topbar">
            <div className="topbar-left">
              <div className="brand-mark brand-mark-sm topbar-brand-hide-xs">
                <img src="./icons/iebe-logo.png" alt="Logo ie-be" />
              </div>
              <div style={{ minWidth: 0, flex: 1 }}>
                <div className="topbar-title">IE-BE Sales</div>
                <div className="faint topbar-sub">
                  {user.email || "Memuat sesi..."}
                </div>
              </div>
            </div>
            <div className="topbar-actions">
              <button
                type="button"
                className="btn btn-sm btn-soft-emerald"
                onClick={() => setRetryCounter((c) => c + 1)}
              >
                <RefreshCw size={14} />
                Refresh
              </button>
              <button
                type="button"
                className="btn-icon"
                onClick={onToggleTheme}
                aria-label="Ubah Tema"
              >
                {theme === "dark" ? <Sun size={17} /> : <Moon size={17} />}
              </button>
            </div>
          </header>

          <main className="app-content">
            <div className="card" style={{ textAlign: "center", maxWidth: 460, margin: "24px auto", width: "100%", display: "flex", flexDirection: "column", gap: 12 }}>
              <div className="brand-mark brand-mark-hero">
                <img src="./icons/iebe-logo.png" alt="Logo ie-be" />
              </div>
              <strong>Memverifikasi Akses Workspace...</strong>
              <div className="muted" style={{ fontSize: 13 }}>
                Menghubungkan akun {user.email} ke database IE-BE Sales. Jika terlalu lama, tekan tombol Refresh Role di bawah.
              </div>
              <div className="row-gap" style={{ justifyContent: "center", gap: 8 }}>
                <button
                  type="button"
                  className="btn btn-primary"
                  onClick={() => setRetryCounter((c) => c + 1)}
                >
                  <RefreshCw size={15} />
                  Muat Ulang Role
                </button>
                <button
                  type="button"
                  className="btn btn-soft-danger"
                  onClick={onSignOut}
                >
                  <LogOut size={15} />
                  Keluar
                </button>
              </div>
            </div>
          </main>
        </div>

        <nav className="mobile-bottom-nav" aria-label="Navigasi Dasar">
          <button
            type="button"
            className="bottom-nav-btn active"
            onClick={() => setRetryCounter((c) => c + 1)}
          >
            <RefreshCw size={18} />
            <span>Refresh Role</span>
          </button>
          <button
            type="button"
            className="bottom-nav-btn"
            onClick={onToggleTheme}
          >
            {theme === "dark" ? <Sun size={18} /> : <Moon size={18} />}
            <span>{theme === "dark" ? "Terang" : "Gelap"}</span>
          </button>
          <button
            type="button"
            className="bottom-nav-btn"
            onClick={onSignOut}
          >
            <LogOut size={18} />
            <span>Keluar</span>
          </button>
        </nav>
      </div>
    );
  }

  if (session.role === "UNAUTHORIZED") {
    return (
      <AccessDeniedScreen
        userEmail={session.userEmail || user.email || ""}
        reason={session.reason}
        onRetry={() => setRetryCounter((c) => c + 1)}
        onSignOut={onSignOut}
      />
    );
  }

  const ownerUid = session.workspaceOwnerUid;

  const handleQuickSale = (store: StoreOutlet) => {
    setPreselectedStoreId(store.id);
    setActiveTab("DAILY");
  };

  const handleQuickMovement = (
    store: StoreOutlet,
    tab?: "TERIMA" | "MUTASI" | "RETUR"
  ) => {
    setStockModalConfig({ kind: "STORE_MOVEMENT", store, initialTab: tab });
  };

  const handleApproveReturn = async (mov: StockMovement, approve: boolean, noteText: string) => {
    try {
      await approveOrRejectReturn(ownerUid, mov.id, approve, noteText);
      notify(approve ? "Retur disetujui." : "Retur ditolak.", "success");
    } catch (err) {
      notify(err instanceof Error ? err.message : "Gagal memproses retur.", "error");
    }
  };

  const handleConfirmReceipt = async (
    mov: StockMovement,
    status: MovementStatus,
    receivedQty: number,
    prevStock: number,
    noteText: string
  ) => {
    try {
      await confirmOrRejectShipmentReceipt(
        ownerUid,
        mov.id,
        status,
        receivedQty,
        prevStock,
        noteText
      );
      notify("Konfirmasi penerimaan barang tersimpan.", "success");
    } catch (err) {
      notify(err instanceof Error ? err.message : "Gagal konfirmasi barang.", "error");
    }
  };

  return (
    <div
      className={`app-shell${isSpgView ? " spg-compact" : ""}`}
      data-role={session.role}
    >
      {/* Desktop Sidebar */}
      <aside className="app-sidebar">
        <div className="sidebar-brand">
          <div className="brand-mark">
            <img src="./icons/iebe-logo.png" alt="Logo ie-be" />
          </div>
          <div style={{ minWidth: 0 }}>
            <div className="brand-title">{profile?.storeName || "IE-BE Sales"}</div>
            <div className="brand-sub">Role: {session.role}</div>
          </div>
        </div>

        <nav className="sidebar-nav" aria-label="Menu Utama">
          {navItems.map((item) => (
            <button
              key={item.id}
              type="button"
              className={`nav-item-btn ${activeTab === item.id ? "active" : ""}`}
              onClick={() => setActiveTab(item.id)}
            >
              {item.icon}
              <span>{item.label}</span>
            </button>
          ))}
        </nav>

        <div className="sidebar-footer">
          {session.role === "OWNER" && previewMode !== "OWNER" && (
            <button
              type="button"
              className="btn btn-sm btn-soft-emerald"
              onClick={() => {
                setPreviewMode("OWNER");
                setActiveTab("DASHBOARD");
              }}
            >
              Kembali ke Mode Owner
            </button>
          )}
          {canInstallPwa && (
            <button type="button" className="btn btn-sm btn-primary" onClick={onInstallPwa}>
              <Download size={14} />
              Install Web App (PWA)
            </button>
          )}
          <div className="row-gap">
            <button
              type="button"
              className="btn btn-sm"
              style={{ flex: 1 }}
              onClick={onToggleTheme}
            >
              {theme === "dark" ? <Sun size={14} /> : <Moon size={14} />}
              {theme === "dark" ? "Terang" : "Gelap"}
            </button>
            <button
              type="button"
              className="btn btn-sm"
              style={{ flex: 1 }}
              onClick={() => setSettingsOpen(true)}
            >
              <Settings size={14} />
              Setelan
            </button>
          </div>
        </div>
      </aside>

      {/* Main Content Wrap */}
      <div className="app-main-wrap">
        <header className="app-topbar">
          <div className="topbar-left">
            <button
              type="button"
              className="btn-icon mobile-only topbar-menu-btn"
              onClick={() => setMobileDrawerOpen(true)}
              aria-label="Buka menu navigasi"
            >
              <Menu size={20} />
            </button>
            <div className="brand-mark brand-mark-sm mobile-only topbar-brand-hide-xs">
              <img src="./icons/iebe-logo.png" alt="Logo ie-be" />
            </div>
            <div style={{ minWidth: 0, flex: 1 }}>
              <div className="topbar-title">
                {navItems.find((i) => i.id === activeTab)?.label ||
                  (activeTab === "DAILY" ? "Input Penjualan Harian" : "IE-BE Sales")}
              </div>
              <div className="faint topbar-sub">
                {session.userEmail} · {session.role}
              </div>
            </div>
          </div>

          <div className="topbar-actions">
            {session.role === "OWNER" && previewMode !== "OWNER" && (
              <button
                type="button"
                className="btn btn-sm btn-soft-emerald mobile-only"
                onClick={() => {
                  setPreviewMode("OWNER");
                  setActiveTab("DASHBOARD");
                }}
              >
                Keluar Preview
              </button>
            )}
            <div className="topbar-sync-slot">
              <SyncStatusBadge syncState={syncState} />
            </div>
            <button
              type="button"
              className="btn-icon mobile-only"
              onClick={onToggleTheme}
              aria-label="Ubah Tema"
            >
              {theme === "dark" ? <Sun size={17} /> : <Moon size={17} />}
            </button>
            <button
              type="button"
              className="btn-icon mobile-only"
              onClick={() => setSettingsOpen(true)}
              aria-label="Pengaturan"
            >
              <Settings size={17} />
            </button>
          </div>
        </header>

        <main className="app-content">
          <SyncStatusBanner
            syncState={syncState}
            errorMessage={syncError}
            compact
            onRetry={() => setRetryCounter((c) => c + 1)}
          />

          {activeTab === "DASHBOARD" && (
            <DashboardPage
              role={session.role}
              stores={stores}
              dailySales={dailySales}
              stockMovements={stockMovements}
              articles={articles}
              monthlyRows={monthlyRows}
              profile={profile}
              selectedYear={selectedYear}
              onSelectYear={setSelectedYear}
              channelFilter={channelFilter}
              onSelectChannelFilter={setChannelFilter}
              onQuickSale={handleQuickSale}
              onQuickMovement={(st) => handleQuickMovement(st)}
              onOpenStoreManager={(ch) => setStoreManagerChannel(ch)}
              onOpenDiscountConfig={() => setDiscountModalOpen(true)}
              onOpenPendingReceipt={() => setActiveTab("SPG_HOME")}
              onApproveReturn={handleApproveReturn}
              onEditReturn={(mov) => setStockModalConfig({ kind: "EDIT_MOVEMENT", movement: mov })}
              previewMode={previewMode}
              onNotify={notify}
              onSwitchPreview={
                session.role === "OWNER"
                  ? (target) => {
                      setPreviewMode(target);
                      setActiveTab(
                        target === "GUDANG" ? "GUDANG_HOME" : target === "SPG" ? "SPG_HOME" : "DASHBOARD"
                      );
                    }
                  : undefined
              }
            />
          )}

          {activeTab === "SHEET" && (
            <SheetPage
              stores={stores}
              dailySales={dailySales}
              stockMovements={stockMovements}
              monthlyRows={monthlyRows}
              profile={profile}
              selectedYear={selectedYear}
              onNotify={notify}
            />
          )}

          {activeTab === "ANALYTICS" && (
            <AnalyticsPage
              stores={stores}
              dailySales={dailySales}
              stockMovements={stockMovements}
              monthlyRows={monthlyRows}
              selectedYear={selectedYear}
              onNotify={notify}
            />
          )}

          {activeTab === "GUDANG_HOME" && (
            <GudangHomePage
              ownerUid={ownerUid}
              role={session.role}
              stores={stores}
              stockMovements={stockMovements}
              articles={articles}
              profile={profile}
              onOpenStockModal={(cfg) => setStockModalConfig(cfg)}
              onOpenArticles={() => setActiveTab("ARTICLES")}
              onNotify={notify}
            />
          )}

          {activeTab === "INVENTORY" && (
            <InventoryPage
              ownerUid={ownerUid}
              role={session.role}
              isSpgMode={isSpgView}
              stores={isSpgView ? spgScopedStores : stores}
              stockMovements={stockMovements}
              articles={articles}
              opnames={opnames}
              opnameSyncMode={opnameSyncMode}
              opnameSyncDetail={opnameSyncDetail}
              onArticleChanged={(art, removed) => {
                setArticles((prev) =>
                  removed
                    ? prev.filter((a) => a.id !== art.id)
                    : [art, ...prev.filter((a) => a.id !== art.id)]
                );
              }}
              onNotify={notify}
            />
          )}

          {activeTab === "ARTICLES" && (
            <ArticlesPage
              ownerUid={ownerUid}
              role={session.role}
              articles={articles}
              syncMode={articleSyncMode}
              syncDetail={articleSyncDetail}
              onNotify={notify}
            />
          )}

          {activeTab === "SPG_HOME" && (
            <SpgHomePage
              role={session.role}
              isSpgMode={isSpgView}
              userEmail={session.userEmail || user.email || ""}
              profile={profile}
              previewSpgEmail={previewSpgEmail}
              onSelectPreviewSpgEmail={setPreviewSpgEmail}
              stores={isSpgView ? spgScopedStores : stores}
              dailySales={dailySales}
              stockMovements={stockMovements}
              onQuickSale={handleQuickSale}
              onQuickMovement={handleQuickMovement}
              onConfirmReceipt={handleConfirmReceipt}
              onApproveReturn={handleApproveReturn}
              onEditReturn={(mov) => setStockModalConfig({ kind: "EDIT_MOVEMENT", movement: mov })}
            />
          )}

          {activeTab === "DAILY" && (
            <DailySalesPage
              ownerUid={ownerUid}
              role={session.role}
              isSpgMode={isSpgView}
              hideSpgQuickInput={hideSpgQuickInput}
              defaultSpgName={user.displayName || profile?.displayName || session.userEmail || user.email || ""}
              stores={isSpgView ? spgScopedStores : stores}
              dailySales={dailySales}
              discountSchemes={discountSchemes}
              articles={articles}
              preselectedStoreId={preselectedStoreId}
              onBackToHome={
                hideSpgQuickInput
                  ? () => setActiveTab(navItems[0]?.id || "SPG_HOME")
                  : undefined
              }
              onNotify={notify}
            />
          )}
        </main>
      </div>

      {/* Mobile Slide-Over Drawer (replaces fixed sidebar on <= 899px) */}
      {mobileDrawerOpen && (
        <div
          className="mobile-drawer-backdrop mobile-only"
          role="dialog"
          aria-modal="true"
          aria-label="Menu Navigasi"
          onClick={(e) => {
            if (e.target === e.currentTarget) setMobileDrawerOpen(false);
          }}
        >
          <aside className="mobile-drawer">
            <div className="mobile-drawer-header">
              <div className="row-gap" style={{ gap: 10, minWidth: 0, flex: 1 }}>
                <div className="brand-mark brand-mark-sm">
                  <img src="./icons/iebe-logo.png" alt="Logo ie-be" />
                </div>
                <div style={{ minWidth: 0 }}>
                  <div className="brand-title" style={{ whiteSpace: "nowrap", overflow: "hidden", textOverflow: "ellipsis" }}>
                    {profile?.storeName || "IE-BE Sales"}
                  </div>
                  <div className="brand-sub">Role: {session.role}</div>
                </div>
              </div>
              <button
                type="button"
                className="btn-icon"
                onClick={() => setMobileDrawerOpen(false)}
                aria-label="Tutup menu"
              >
                <X size={18} />
              </button>
            </div>

            <nav className="mobile-drawer-nav" aria-label="Menu Mobile">
              {navItems.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  className={`nav-item-btn ${activeTab === item.id ? "active" : ""}`}
                  onClick={() => {
                    setActiveTab(item.id);
                    setMobileDrawerOpen(false);
                  }}
                >
                  {item.icon}
                  <span>{item.label}</span>
                </button>
              ))}
            </nav>

            <div className="mobile-drawer-footer">
              {session.role === "OWNER" && previewMode !== "OWNER" && (
                <button
                  type="button"
                  className="btn btn-sm btn-soft-emerald"
                  onClick={() => {
                    setPreviewMode("OWNER");
                    setActiveTab("DASHBOARD");
                    setMobileDrawerOpen(false);
                  }}
                >
                  Kembali ke Mode Owner
                </button>
              )}
              {canInstallPwa && (
                <button
                  type="button"
                  className="btn btn-sm btn-primary"
                  onClick={() => {
                    setMobileDrawerOpen(false);
                    onInstallPwa();
                  }}
                >
                  <Download size={14} />
                  Install Web App (PWA)
                </button>
              )}
              <div className="row-gap" style={{ gap: 8 }}>
                <button
                  type="button"
                  className="btn btn-sm"
                  style={{ flex: 1 }}
                  onClick={() => {
                    setMobileDrawerOpen(false);
                    setRetryCounter((c) => c + 1);
                  }}
                >
                  <RefreshCw size={14} />
                  Refresh Role
                </button>
                <button
                  type="button"
                  className="btn btn-sm"
                  style={{ flex: 1 }}
                  onClick={onToggleTheme}
                >
                  {theme === "dark" ? <Sun size={14} /> : <Moon size={14} />}
                  {theme === "dark" ? "Terang" : "Gelap"}
                </button>
              </div>
              <button
                type="button"
                className="btn btn-sm"
                onClick={() => {
                  setMobileDrawerOpen(false);
                  setSettingsOpen(true);
                }}
              >
                <Settings size={14} />
                Setelan & Akun
              </button>
            </div>
          </aside>
        </div>
      )}

      {/* Mobile Bottom Nav (compact primary tabs + Menu drawer trigger when >4 items) */}
      <nav className="mobile-bottom-nav" aria-label="Navigasi Bawah">
        {(navItems.length > 4 ? navItems.slice(0, 4) : navItems).map((item) => (
          <button
            key={item.id}
            type="button"
            className={`bottom-nav-btn ${activeTab === item.id ? "active" : ""}`}
            onClick={() => setActiveTab(item.id)}
          >
            {item.icon}
            <span>{item.label}</span>
          </button>
        ))}
        {navItems.length > 4 && (
          <button
            type="button"
            className={`bottom-nav-btn ${
              navItems.slice(4).some((i) => i.id === activeTab) ? "active" : ""
            }`}
            onClick={() => setMobileDrawerOpen(true)}
            aria-label="Menu lainnya"
          >
            <Menu size={18} />
            <span>Menu</span>
          </button>
        )}
      </nav>

      {/* Modals */}
      {stockModalConfig && (
        <StockMovementModal
          ownerUid={ownerUid}
          role={session.role}
          isSpgMode={isSpgView}
          stores={isSpgView ? spgScopedStores : stores}
          existingMovements={stockMovements}
          articles={articles}
          config={stockModalConfig}
          onClose={() => setStockModalConfig(null)}
          onSaved={(msg) => notify(msg, "success")}
          onNotify={notify}
        />
      )}

      {discountModalOpen && (
        <DiscountConfigModal
          ownerUid={ownerUid}
          schemes={discountSchemes}
          onClose={() => setDiscountModalOpen(false)}
          onNotify={notify}
        />
      )}

      {storeManagerChannel && (
        <StoreManagementModal
          ownerUid={ownerUid}
          initialChannel={storeManagerChannel}
          stores={stores}
          onClose={() => setStoreManagerChannel(null)}
          onNotify={notify}
          onAddressUpdated={() => setStores((prev) => mergeStoresWithAddressCache(ownerUid, prev))}
        />
      )}

      {settingsOpen && (
        <SettingsModal
          ownerUid={ownerUid}
          role={session.role}
          userEmail={session.userEmail || user.email || ""}
          profile={profile}
          stores={stores}
          theme={theme}
          onToggleTheme={onToggleTheme}
          canInstallPwa={canInstallPwa}
          onInstallPwa={onInstallPwa}
          onSignOut={onSignOut}
          onClose={() => setSettingsOpen(false)}
          onNotify={notify}
          hideSpgQuickInput={hideSpgQuickInputFlag}
          onToggleHideSpgQuickInput={handleToggleHideSpgQuickInput}
        />
      )}

      {/* Toasts */}
      <div className="toast-container" aria-live="polite">
        {toasts.map((t) => (
          <div key={t.id} className={`toast-item ${t.kind}`}>
            {t.text}
          </div>
        ))}
      </div>
    </div>
  );
}

export function App() {
  const [user, setUser] = useState<User | null>(null);
  const [authReady, setAuthReady] = useState(false);
  const [authBusy, setAuthBusy] = useState(false);
  const [authError, setAuthError] = useState<string | null>(null);
  const [installPrompt, setInstallPrompt] = useState<BeforeInstallPromptEvent | null>(null);
  const [theme, setTheme] = useState<ThemeMode>(() => {
    const saved = localStorage.getItem("iebe_theme");
    return saved === "light" ? "light" : "dark";
  });

  useEffect(() => {
    document.documentElement.setAttribute("data-theme", theme);
    localStorage.setItem("iebe_theme", theme);
  }, [theme]);

  useEffect(() => {
    getRedirectResult(firebaseAuth).catch((err) => {
      const code = (err as { code?: string })?.code ?? "";
      if (code === "auth/unauthorized-domain") {
        setAuthError(
          `Domain "${window.location.hostname}" belum terdaftar di Authorized domains Firebase (${FIREBASE_CONFIG.projectId} / ${FIREBASE_CONFIG.authDomain}). Tambahkan domain ini di Authentication → Settings → Authorized domains.`
        );
      } else if (err instanceof Error && err.message) {
        setAuthError(err.message);
      }
    });
    return onAuthStateChanged(firebaseAuth, (u) => {
      setUser(u);
      setAuthReady(true);
    });
  }, []);

  useEffect(() => {
    const handler = (e: Event) => {
      e.preventDefault();
      setInstallPrompt(e as BeforeInstallPromptEvent);
    };
    window.addEventListener("beforeinstallprompt", handler);
    return () => window.removeEventListener("beforeinstallprompt", handler);
  }, []);

  const handleSignIn = async () => {
    setAuthBusy(true);
    setAuthError(null);
    try {
      await signInWithPopup(firebaseAuth, googleProvider);
    } catch (err) {
      const code = (err as { code?: string })?.code ?? "";
      if (
        code === "auth/popup-blocked" ||
        code === "auth/operation-not-supported-in-this-environment"
      ) {
        await signInWithRedirect(firebaseAuth, googleProvider);
        return;
      }
      if (code === "auth/unauthorized-domain") {
        setAuthError(
          `Domain "${window.location.hostname}" belum terdaftar di Authorized domains Firebase (${FIREBASE_CONFIG.projectId} / ${FIREBASE_CONFIG.authDomain}). Tambahkan domain ini di Authentication → Settings → Authorized domains.`
        );
      } else if (code !== "auth/popup-closed-by-user") {
        setAuthError(err instanceof Error ? err.message : "Gagal masuk dengan Google.");
      }
    } finally {
      setAuthBusy(false);
    }
  };

  const handleInstallPwa = async () => {
    if (!installPrompt) return;
    await installPrompt.prompt();
    const res = await installPrompt.userChoice;
    if (res.outcome === "accepted") setInstallPrompt(null);
  };

  const handleSignOut = async () => {
    await signOut(firebaseAuth);
  };

  const toggleTheme = () => setTheme((t) => (t === "dark" ? "light" : "dark"));

  if (!authReady) {
    return (
      <div className="auth-page">
        <div className="auth-card" style={{ textAlign: "center" }}>
          <div className="brand-mark brand-mark-hero">
            <img src="./icons/iebe-logo.png" alt="Logo ie-be" />
          </div>
          <strong>Memuat IE-BE Sales...</strong>
        </div>
      </div>
    );
  }

  return (
    <ErrorBoundary>
      {!user ? (
        <AuthScreen
          loading={authBusy}
          errorMessage={authError}
          onSignIn={handleSignIn}
          canInstallPwa={installPrompt !== null}
          onInstallPwa={handleInstallPwa}
        />
      ) : (
        <AuthenticatedWorkspace
          key={user.uid}
          user={user}
          theme={theme}
          onToggleTheme={toggleTheme}
          canInstallPwa={installPrompt !== null}
          onInstallPwa={handleInstallPwa}
          onSignOut={handleSignOut}
        />
      )}
    </ErrorBoundary>
  );
}
