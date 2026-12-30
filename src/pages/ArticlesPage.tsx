import {
  Archive,
  ArchiveRestore,
  Camera,
  Database,
  Download,
  Edit3,
  FileJson,
  FileSpreadsheet,
  ImagePlus,
  Link2,
  Plus,
  Search,
  Sparkles,
  Trash2,
  Upload,
  X,
} from "lucide-react";
import { useMemo, useRef, useState } from "react";
import type { ArticleMaster, WorkspaceRole } from "../types/models";
import { GARMENT_SIZES } from "../types/models";
import {
  deleteArticle,
  saveArticle,
  saveArticlesBulk,
  setArticleArchived,
  type ArticleSyncMode,
} from "../services/articleRepository";
import { flushPendingSpgQueue, loadPendingSpgArticles } from "../services/spgArticleQueue";
import {
  downloadArticlesCsv,
  downloadArticlesExcel,
  downloadArticlesJson,
  parseArticleImportFile,
  type ParsedImportRow,
} from "../utils/articleExport";
import { formatNumber, formatRupiah } from "../utils/formatters";
import {
  SKU_CATEGORY_MAP,
  SKU_COLOR_MAP,
  mapSkuCategoryCode,
  mapSkuColorCode,
  parseSkuCode,
} from "../utils/skuParser";
import { normalizeScannedSku, openSkuCameraScanner } from "../utils/openSkuCameraScanner";
import { ArticlePhotoThumb } from "../components/ArticlePhotoThumb";
import {
  compressArticleImageFile,
  estimateDataUrlKb,
  isValidHttpPhotoUrl,
  resolveArticlePhoto,
} from "../utils/articlePhoto";

interface ArticlesPageProps {
  ownerUid: string;
  role: WorkspaceRole;
  articles: ArticleMaster[];
  syncMode: ArticleSyncMode;
  syncDetail: string;
  onNotify: (msg: string, kind?: "success" | "error") => void;
}

export function ArticlesPage({
  ownerUid,
  role,
  articles,
  syncMode,
  syncDetail,
  onNotify,
}: ArticlesPageProps) {
  const isOwner = role === "OWNER";
  const canEdit = role === "OWNER" || role === "SPV" || role === "GUDANG";

  const [search, setSearch] = useState("");
  const [catFilter, setCatFilter] = useState("ALL");
  const [colorFilter, setColorFilter] = useState("ALL");
  const [statusFilter, setStatusFilter] = useState<"ACTIVE" | "NEEDS_REVIEW" | "ARCHIVED" | "ALL">("ACTIVE");
  const [pendingQueueCount, setPendingQueueCount] = useState(
    () => loadPendingSpgArticles(ownerUid).length
  );
  const [syncingQueue, setSyncingQueue] = useState(false);

  // Form Modal
  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<ArticleMaster | null>(null);
  const [articleCode, setArticleCode] = useState("");
  const [namaBarang, setNamaBarang] = useState("");
  const [categoryCode, setCategoryCode] = useState("");
  const [categoryName, setCategoryName] = useState("");
  const [colorCode, setColorCode] = useState("");
  const [colorName, setColorName] = useState("");
  const [hargaDefault, setHargaDefault] = useState("0");
  const [hargaModal, setHargaModal] = useState("");
  const [sizes, setSizes] = useState<string[]>([...GARMENT_SIZES]);
  const [photoUrl, setPhotoUrl] = useState("");
  const [photoData, setPhotoData] = useState("");
  const [photoMeta, setPhotoMeta] = useState("");
  const [photoError, setPhotoError] = useState("");
  const [photoCompressing, setPhotoCompressing] = useState(false);
  const [previewArticle, setPreviewArticle] = useState<ArticleMaster | null>(null);
  const [saving, setSaving] = useState(false);
  const [unknownCatHint, setUnknownCatHint] = useState(false);

  // Import Modal
  const fileRef = useRef<HTMLInputElement | null>(null);
  const photoGalleryRef = useRef<HTMLInputElement | null>(null);
  const photoCameraRef = useRef<HTMLInputElement | null>(null);
  const articleCodeInputRef = useRef<HTMLInputElement | null>(null);
  const [importOpen, setImportOpen] = useState(false);
  const [importRows, setImportRows] = useState<ParsedImportRow[]>([]);
  const [importFileName, setImportFileName] = useState("");
  const [conflictMode, setConflictMode] = useState<"UPDATE" | "SKIP">("UPDATE");
  const [importing, setImporting] = useState(false);

  const availableCategories = useMemo(() => {
    const map = new Map<string, string>(Object.entries(SKU_CATEGORY_MAP));
    for (const a of articles) {
      if (a.categoryCode && !map.has(a.categoryCode)) {
        map.set(a.categoryCode, a.categoryName || a.categoryCode);
      }
    }
    return Array.from(map.entries()).sort((a, b) => a[0].localeCompare(b[0]));
  }, [articles]);

  const availableColors = useMemo(() => {
    const map = new Map<string, string>(Object.entries(SKU_COLOR_MAP));
    for (const a of articles) {
      if (a.colorCode && !map.has(a.colorCode)) {
        map.set(a.colorCode, a.colorName || a.colorCode);
      }
    }
    return Array.from(map.entries()).sort((a, b) => a[0].localeCompare(b[0]));
  }, [articles]);

  const filteredArticles = useMemo(() => {
    const q = search.trim().toLowerCase();
    return articles.filter((a) => {
      if (statusFilter === "ACTIVE" && a.archived) return false;
      if (statusFilter === "NEEDS_REVIEW" && (a.archived || !a.needsReview)) return false;
      if (statusFilter === "ARCHIVED" && !a.archived) return false;
      if (catFilter !== "ALL" && a.categoryCode !== catFilter) return false;
      if (colorFilter !== "ALL" && a.colorCode !== colorFilter) return false;
      if (!q) return true;
      return (
        a.articleCode.toLowerCase().includes(q) ||
        a.namaBarang.toLowerCase().includes(q) ||
        a.categoryCode.toLowerCase().includes(q) ||
        a.categoryName.toLowerCase().includes(q) ||
        a.colorCode.toLowerCase().includes(q) ||
        a.colorName.toLowerCase().includes(q)
      );
    });
  }, [articles, search, catFilter, colorFilter, statusFilter]);

  const stats = useMemo(
    () => ({
      active: articles.filter((a) => !a.archived).length,
      needsReview: articles.filter((a) => !a.archived && a.needsReview).length,
      archived: articles.filter((a) => a.archived).length,
      cats: new Set(articles.map((a) => a.categoryCode).filter(Boolean)).size,
      colors: new Set(articles.map((a) => a.colorCode).filter(Boolean)).size,
    }),
    [articles]
  );

  const openNewForm = () => {
    setEditing(null);
    setArticleCode("");
    setNamaBarang("");
    setCategoryCode("");
    setCategoryName("");
    setColorCode("");
    setColorName("");
    setHargaDefault("0");
    setHargaModal("");
    setSizes([...GARMENT_SIZES]);
    setPhotoUrl("");
    setPhotoData("");
    setPhotoMeta("");
    setPhotoError("");
    setUnknownCatHint(false);
    setFormOpen(true);
  };

  const openEditForm = (a: ArticleMaster) => {
    setEditing(a);
    setArticleCode(a.articleCode);
    setNamaBarang(a.namaBarang);
    setCategoryCode(a.categoryCode);
    setCategoryName(a.categoryName);
    setColorCode(a.colorCode);
    setColorName(a.colorName);
    setHargaDefault(String(a.hargaDefault || 0));
    setHargaModal(a.hargaModal !== undefined ? String(a.hargaModal) : "");
    setSizes(a.sizes.length > 0 ? a.sizes : [...GARMENT_SIZES]);
    setPhotoUrl(a.photoUrl || "");
    setPhotoData(a.photoData || "");
    setPhotoMeta(a.photoData ? `Foto tersimpan (~${estimateDataUrlKb(a.photoData)} KB)` : a.photoUrl ? "Sumber: URL eksternal" : "");
    setPhotoError("");
    setUnknownCatHint(Boolean(a.categoryCode && !SKU_CATEGORY_MAP[a.categoryCode]));
    setFormOpen(true);
  };

  const handleSelectPhotoFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;
    setPhotoCompressing(true);
    setPhotoError("");
    try {
      const compressed = await compressArticleImageFile(file);
      setPhotoData(compressed.dataUrl);
      setPhotoUrl("");
      setPhotoMeta(`${compressed.width}×${compressed.height}px · ~${compressed.sizeKb} KB (terkompresi)`);
    } catch (err) {
      const msg = err instanceof Error ? err.message : "Gagal memproses foto.";
      setPhotoError(msg);
      onNotify(msg, "error");
    } finally {
      setPhotoCompressing(false);
    }
  };

  const handleClearPhoto = () => {
    setPhotoUrl("");
    setPhotoData("");
    setPhotoMeta("");
    setPhotoError("");
  };

  const handleAutoParseCode = (rawInput: string) => {
    const clean = normalizeScannedSku(rawInput);
    const parsed = parseSkuCode(clean);
    setArticleCode(clean);
    articleCodeInputRef.current?.setCustomValidity("");
    if (parsed.isNumericOnly) {
      setUnknownCatHint(false);
      return;
    }
    if (!editing && parsed.categoryCode) {
      setCategoryCode(parsed.categoryCode);
      setCategoryName(parsed.categoryName);
      setUnknownCatHint(!parsed.isKnownCategory);
      if (!namaBarang.trim() || namaBarang === categoryName) {
        setNamaBarang(parsed.categoryName);
      }
    }
    if (!editing && parsed.colorCode) {
      setColorCode(parsed.colorCode);
      setColorName(parsed.colorName);
    }
  };

  const handleScanArticleCamera = () => {
    openSkuCameraScanner({
      title: "Scan SKU · Master Artikel",
      targetInput: articleCodeInputRef.current,
      autoEnter: false,
      onDetected: (sku) => {
        handleAutoParseCode(sku);
        const parsed = parseSkuCode(sku);
        if (parsed.isNumericOnly) {
          onNotify(
            `Raw barcode angka (${sku}) terdeteksi. Jangan gunakan angka murni sebagai kode artikel tanpa pola SKU.`,
            "error"
          );
          return;
        }
        onNotify(
          `Raw: ${sku} -> SKU: ${parsed.articleCode} (${parsed.categoryName || parsed.categoryCode || "Tanpa kategori"})`,
          "success"
        );
      },
      onError: (msg) => onNotify(msg, "error"),
    });
  };

  const handleCategoryCodeChange = (val: string) => {
    const up = val.trim().toUpperCase();
    setCategoryCode(up);
    const info = mapSkuCategoryCode(up);
    setCategoryName(info.name);
    setUnknownCatHint(Boolean(up && !info.known));
  };

  const handleColorCodeChange = (val: string) => {
    const up = val.trim().toUpperCase();
    setColorCode(up);
    if (up) {
      const info = mapSkuColorCode(up);
      setColorName(info.name);
    }
  };

  const toggleSizeChip = (sz: string) => {
    setSizes((prev) =>
      prev.includes(sz) ? prev.filter((x) => x !== sz) : [...prev, sz]
    );
  };

  const handleSaveForm = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!articleCode.trim()) {
      onNotify("Kode artikel wajib diisi.", "error");
      return;
    }
    const trimmedPhotoUrl = photoUrl.trim();
    if (trimmedPhotoUrl && !isValidHttpPhotoUrl(trimmedPhotoUrl)) {
      const msg = "URL foto harus diawali https:// atau http:// dan maksimal 2048 karakter.";
      setPhotoError(msg);
      onNotify(msg, "error");
      return;
    }
    setSaving(true);
    try {
      const parsed = parseSkuCode(articleCode);
      const res = await saveArticle(ownerUid, isOwner, {
        existingId: editing?.id ?? null,
        articleCode: editing ? articleCode : parsed.articleCode || articleCode,
        namaBarang: namaBarang.trim() || categoryName.trim() || articleCode.trim(),
        categoryCode,
        categoryName: categoryName.trim() || categoryCode,
        colorCode,
        colorName: colorName.trim() || colorCode,
        hargaDefault: Math.max(0, Math.round(Number(hargaDefault) || 0)),
        hargaModal:
          isOwner && hargaModal.trim() !== ""
            ? Math.max(0, Math.round(Number(hargaModal) || 0))
            : undefined,
        sizes: sizes.length > 0 ? sizes : [...GARMENT_SIZES],
        archived: editing?.archived ?? false,
        needsReview: false,
        source: editing ? editing.source : "MANUAL",
        photoUrl: trimmedPhotoUrl,
        photoData: photoData || "",
      });
      setFormOpen(false);
      onNotify(
        res.mode === "FIRESTORE"
          ? res.errorMessage || "Artikel berhasil disimpan ke Firestore."
          : `Artikel disimpan lokal (${res.errorMessage || "offline/izin Firestore terbatas"}).`,
        res.mode === "FIRESTORE" && !res.errorMessage ? "success" : "error"
      );
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal menyimpan artikel.", "error");
    } finally {
      setSaving(false);
    }
  };

  const handleArchiveToggle = async (a: ArticleMaster) => {
    const mode = await setArticleArchived(ownerUid, a, !a.archived);
    onNotify(
      `${a.articleCode} ${!a.archived ? "diarsipkan" : "dipulihkan"}${
        mode === "LOCAL_FALLBACK" ? " (lokal)" : ""
      }.`,
      "success"
    );
  };

  const handleDelete = async (a: ArticleMaster) => {
    if (!isOwner) return;
    if (!window.confirm(`Hapus permanen artikel "${a.articleCode}"?`)) return;
    const mode = await deleteArticle(ownerUid, a.id);
    onNotify(
      `Artikel ${a.articleCode} dihapus${mode === "LOCAL_FALLBACK" ? " (lokal)" : ""}.`,
      "success"
    );
  };

  const handlePickImportFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const parsed = await parseArticleImportFile(file, articles, isOwner);
      setImportFileName(file.name);
      setImportRows(parsed);
      setImportOpen(true);
    } catch (err) {
      onNotify(
        err instanceof Error ? err.message : "Gagal membaca file import CSV/Excel.",
        "error"
      );
    } finally {
      if (fileRef.current) fileRef.current.value = "";
    }
  };

  const importSummary = useMemo(() => {
    const invalid = importRows.filter((r) => r.errors.length > 0).length;
    const duplicates = importRows.filter((r) => r.errors.length === 0 && r.isDuplicate).length;
    const fresh = importRows.filter((r) => r.errors.length === 0 && !r.isDuplicate).length;
    return { total: importRows.length, invalid, duplicates, fresh };
  }, [importRows]);

  const handleConfirmImport = async () => {
    const validDrafts = importRows
      .filter((r) => r.errors.length === 0)
      .map((r) => r.draft);
    if (validDrafts.length === 0) {
      onNotify("Tidak ada baris valid untuk diimpor.", "error");
      return;
    }
    setImporting(true);
    try {
      const res = await saveArticlesBulk(
        ownerUid,
        isOwner,
        articles,
        validDrafts,
        conflictMode
      );
      setImportOpen(false);
      setImportRows([]);
      onNotify(
        `Import selesai: ${res.inserted} baru, ${res.updated} diperbarui, ${res.skipped} dilewati${
          res.mode === "LOCAL_FALLBACK" ? " (cache lokal)" : ""
        }.`,
        "success"
      );
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal memproses import.", "error");
    } finally {
      setImporting(false);
    }
  };

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      {/* Header & Actions */}
      <div className="card">
        <div className="row-between">
          <div>
            <div className="row-gap">
              <Database size={20} color="var(--emerald)" />
              <h2 style={{ margin: 0, fontSize: 18 }}>Database Artikel (Master SKU)</h2>
              <span
                className={`badge ${
                  syncMode === "FIRESTORE"
                    ? "badge-emerald"
                    : syncMode === "CACHE"
                    ? "badge-indigo"
                    : "badge-amber"
                }`}
                title={syncDetail}
              >
                {syncMode === "FIRESTORE"
                  ? "Firestore Live"
                  : syncMode === "CACHE"
                  ? "Cache Offline"
                  : "Fallback Lokal"}
              </span>
            </div>
            <div className="muted" style={{ fontSize: 12.5, marginTop: 3 }}>
              Parser otomatis kode kategori (`sku.slice(1, 3)`), warna 3 huruf, size (`S–5XL`), dan
              harga default untuk Surat Jalan & Gudang.
            </div>
          </div>

          <div className="row-gap">
            {canEdit && (
              <>
                <input
                  ref={fileRef}
                  type="file"
                  accept=".csv,.xlsx,.xls,.json"
                  style={{ display: "none" }}
                  onChange={handlePickImportFile}
                />
                <button
                  type="button"
                  className="btn btn-sm"
                  onClick={() => fileRef.current?.click()}
                >
                  <Upload size={14} />
                  Import CSV/Excel
                </button>
                <button type="button" className="btn btn-sm btn-primary" onClick={openNewForm}>
                  <Plus size={14} />
                  Tambah Artikel
                </button>
              </>
            )}
          </div>
        </div>

        <div className="row-between" style={{ marginTop: 12 }}>
          <div className="chip-row">
            <span className="badge badge-emerald">Aktif: {formatNumber(stats.active)}</span>
            <span className="badge badge-neutral">Arsip: {formatNumber(stats.archived)}</span>
            <span className="badge badge-indigo">Kategori: {stats.cats}</span>
            <span className="badge badge-violet">Warna: {stats.colors}</span>
          </div>

          <div className="row-gap">
            <button
              type="button"
              className="btn btn-sm"
              disabled={articles.length === 0}
              onClick={() => {
                downloadArticlesCsv(articles, isOwner);
                onNotify("Export CSV UTF-8 BOM selesai.", "success");
              }}
            >
              <Download size={13} />
              CSV
            </button>
            <button
              type="button"
              className="btn btn-sm"
              disabled={articles.length === 0}
              onClick={async () => {
                await downloadArticlesExcel(articles, isOwner);
                onNotify("Export Excel (.xlsx) selesai.", "success");
              }}
            >
              <FileSpreadsheet size={13} />
              Excel
            </button>
            <button
              type="button"
              className="btn btn-sm"
              disabled={articles.length === 0}
              onClick={() => {
                downloadArticlesJson(articles, isOwner);
                onNotify("Backup JSON Master Artikel diunduh.", "success");
              }}
            >
              <FileJson size={13} />
              JSON
            </button>
          </div>
        </div>
      </div>

      {/* Category Reference Chips */}
      <div className="card-tint" style={{ display: "flex", flexDirection: "column", gap: 6 }}>
        <div className="row-gap" style={{ fontSize: 12, fontWeight: 700 }}>
          <Sparkles size={14} color="var(--emerald)" />
          Pemetaan Kategori Otomatis (`sku.slice(1, 3)`) & Warna Standar
        </div>
        <div className="chip-row">
          {Object.entries(SKU_CATEGORY_MAP).map(([code, name]) => (
            <span key={code} className="badge badge-neutral">
              <strong>{code}</strong>: {name}
            </span>
          ))}
        </div>
      </div>

      {pendingQueueCount > 0 && canEdit && (
        <div className="banner banner-amber" style={{ fontSize: 12.5 }}>
          <div>
            <strong>{pendingQueueCount} artikel dari antrean lokal menunggu sinkronisasi ke Firestore.</strong>
            <div className="muted">
              Klik sinkronkan setelah koneksi stabil atau rules sudah diperbarui.
            </div>
          </div>
          <button
            type="button"
            className="btn btn-sm btn-primary"
            disabled={syncingQueue}
            onClick={async () => {
              setSyncingQueue(true);
              try {
                const res = await flushPendingSpgQueue(ownerUid, isOwner);
                setPendingQueueCount(res.remaining);
                onNotify(
                  res.synced > 0
                    ? `${res.synced} artikel antrean disinkronkan ke Firestore.`
                    : "Belum bisa sinkron ke Firestore (cek rules / koneksi).",
                  res.synced > 0 ? "success" : "error"
                );
              } finally {
                setSyncingQueue(false);
              }
            }}
          >
            <Database size={13} />
            {syncingQueue ? "Menyinkronkan..." : "Sinkronkan Antrean"}
          </button>
        </div>
      )}

      {/* Search & Filters */}
      <div className="card">
        <div className="grid-3">
          <div className="field-group">
            <label className="field-label">Cari Artikel / Nama / Warna</label>
            <div style={{ position: "relative" }}>
              <Search
                size={15}
                style={{ position: "absolute", left: 11, top: 12, color: "var(--text-faint)" }}
              />
              <input
                type="search"
                className="input"
                style={{ paddingLeft: 34 }}
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Misal: A1BP8006, WHT, POLO..."
              />
            </div>
          </div>

          <div className="field-group">
            <label className="field-label">Filter Kategori</label>
            <select
              className="select"
              value={catFilter}
              onChange={(e) => setCatFilter(e.target.value)}
            >
              <option value="ALL">Semua Kategori</option>
              {availableCategories.map(([code, name]) => (
                <option key={code} value={code}>
                  {code} — {name}
                </option>
              ))}
            </select>
          </div>

          <div className="field-group">
            <label className="field-label">Filter Warna & Status</label>
            <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(120px, 1fr))", gap: 6 }}>
              <select
                className="select"
                value={colorFilter}
                onChange={(e) => setColorFilter(e.target.value)}
              >
                <option value="ALL">Semua Warna</option>
                {availableColors.map(([code, name]) => (
                  <option key={code} value={code}>
                    {code} — {name}
                  </option>
                ))}
              </select>
              <select
                className="select"
                value={statusFilter}
                onChange={(e) => setStatusFilter(e.target.value as "ACTIVE" | "NEEDS_REVIEW" | "ARCHIVED" | "ALL")}
              >
                <option value="ACTIVE">Aktif</option>
                <option value="NEEDS_REVIEW">Perlu Review ({stats.needsReview})</option>
                <option value="ARCHIVED">Arsip</option>
                <option value="ALL">Semua</option>
              </select>
            </div>
          </div>
        </div>
      </div>

      {/* Articles Table */}
      <div className="card" style={{ padding: 12 }}>
        {filteredArticles.length === 0 ? (
          <div className="empty-state">
            Belum ada artikel yang cocok. Klik <strong>Tambah Artikel</strong> atau{" "}
            <strong>Import CSV/Excel</strong> untuk mengisi Database Artikel.
          </div>
        ) : (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th className="c" style={{ width: 52 }}>Foto</th>
                  <th>Kode Artikel</th>
                  <th>Nama Barang</th>
                  <th>Kategori</th>
                  <th>Warna</th>
                  <th>Ukuran</th>
                  <th className="r">Harga Default</th>
                  {isOwner && <th className="r">Harga Modal</th>}
                  <th className="c">Sumber</th>
                  <th className="r">Aksi</th>
                </tr>
              </thead>
              <tbody>
                {filteredArticles.map((a) => {
                  const thumbSrc = resolveArticlePhoto(a);
                  return (
                  <tr key={a.id} style={a.archived ? { opacity: 0.65 } : undefined}>
                    <td className="c">
                      <div style={{ display: "inline-flex", justifyContent: "center" }}>
                        <ArticlePhotoThumb
                          src={thumbSrc}
                          alt={a.articleCode}
                          size={40}
                          onClick={thumbSrc ? () => setPreviewArticle(a) : undefined}
                          title={thumbSrc ? `Lihat foto ${a.articleCode}` : "Belum ada foto"}
                        />
                      </div>
                    </td>
                    <td>
                      <strong style={{ fontFamily: "monospace" }}>{a.articleCode}</strong>
                      {a.archived && (
                        <div>
                          <span className="badge badge-neutral">Arsip</span>
                        </div>
                      )}
                    </td>
                    <td>{a.namaBarang}</td>
                    <td>
                      <span className="badge badge-neutral">
                        {a.categoryCode || "-"}
                      </span>{" "}
                      <span style={{ fontSize: 12 }}>{a.categoryName}</span>
                    </td>
                    <td>
                      {a.colorCode ? (
                        <span className="badge badge-indigo">
                          {a.colorCode} · {a.colorName}
                        </span>
                      ) : (
                        "-"
                      )}
                    </td>
                    <td style={{ fontSize: 11.5 }}>{a.sizes.join(", ") || "-"}</td>
                    <td className="r tabular">
                      <strong>{formatRupiah(a.hargaDefault)}</strong>
                    </td>
                    {isOwner && (
                      <td className="r tabular muted">
                        {a.hargaModal !== undefined ? formatRupiah(a.hargaModal) : "-"}
                      </td>
                    )}
                    <td className="c">
                      <div style={{ display: "flex", flexDirection: "column", alignItems: "center", gap: 4 }}>
                        <span className={`badge ${a.source === "inventory_scan_auto" ? "badge-indigo" : "badge-neutral"}`}>
                          {a.source === "inventory_scan_auto" ? "Scan Inventori" : a.source}
                        </span>
                        {a.needsReview && (
                          <span className="badge badge-amber">Perlu Review</span>
                        )}
                      </div>
                    </td>
                    <td className="r">
                      {canEdit && (
                        <div className="row-gap" style={{ justifyContent: "flex-end" }}>
                          <button
                            type="button"
                            className="btn btn-sm"
                            title="Edit"
                            onClick={() => openEditForm(a)}
                          >
                            <Edit3 size={13} />
                          </button>
                          <button
                            type="button"
                            className="btn btn-sm"
                            title={a.archived ? "Pulihkan" : "Arsipkan"}
                            onClick={() => handleArchiveToggle(a)}
                          >
                            {a.archived ? <ArchiveRestore size={13} /> : <Archive size={13} />}
                          </button>
                          {isOwner && (
                            <button
                              type="button"
                              className="btn btn-sm btn-soft-danger"
                              title="Hapus Permanen"
                              onClick={() => handleDelete(a)}
                            >
                              <Trash2 size={13} />
                            </button>
                          )}
                        </div>
                      )}
                    </td>
                  </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Add/Edit Modal */}
      {formOpen && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 620 }}>
            <div className="modal-header">
              <strong>{editing ? `Edit Artikel · ${editing.articleCode}` : "Tambah Artikel / Master SKU"}</strong>
              <button
                type="button"
                className="btn-icon"
                onClick={() => setFormOpen(false)}
                aria-label="Tutup"
              >
                <X size={18} />
              </button>
            </div>
            <form onSubmit={handleSaveForm}>
              <div className="modal-body">
                <div className="field-group">
                  <div className="row-between" style={{ gap: 8, marginBottom: 4 }}>
                    <label className="field-label" style={{ margin: 0 }}>
                      Kode Artikel / Input SKU (contoh: A1BP8006WHTM)
                    </label>
                    <button
                      type="button"
                      className="btn btn-sm btn-indigo"
                      style={{ minHeight: 34, padding: "4px 10px" }}
                      onClick={handleScanArticleCamera}
                    >
                      <Camera size={14} />
                      Scan Kamera
                    </button>
                  </div>
                  <input
                    ref={articleCodeInputRef}
                    type="text"
                    className="input"
                    style={{ fontFamily: "monospace", textTransform: "uppercase" }}
                    value={articleCode}
                    onChange={(e) => handleAutoParseCode(e.target.value)}
                    placeholder="Ketik / scan SKU untuk deteksi otomatis..."
                    required
                  />
                  {!editing && articleCode.trim().length >= 4 && (() => {
                    const p = parseSkuCode(articleCode);
                    if (p.isNumericOnly) {
                      return (
                        <div className="muted" style={{ fontSize: 11.5, color: "var(--amber)" }}>
                          Raw: <strong>{p.rawBarcode}</strong> {"->"} SKU:{" "}
                          <strong>Belum valid (hanya angka)</strong> — gunakan kode artikel pola huruf+angka.
                        </div>
                      );
                    }
                    return (
                      <div className="muted" style={{ fontSize: 11.5 }}>
                        Raw: <strong>{p.rawBarcode}</strong> {"->"} SKU: <strong>{p.articleCode}</strong> ·
                        Kategori <strong>{p.categoryCode || "-"}</strong> ({p.categoryName || "-"}) · Warna{" "}
                        <strong>{p.colorCode || "-"}</strong>
                        {p.size ? ` · Size ${p.size}` : ""}
                      </div>
                    );
                  })()}
                </div>

                <div className="field-group">
                  <label className="field-label">Nama Barang</label>
                  <input
                    type="text"
                    className="input"
                    value={namaBarang}
                    onChange={(e) => setNamaBarang(e.target.value)}
                    placeholder="Contoh: TEE CASUAL PENDEK"
                    required
                  />
                </div>

                <div className="grid-2">
                  <div className="field-group">
                    <label className="field-label">Kode Kategori (2 digit)</label>
                    <input
                      type="text"
                      className="input"
                      value={categoryCode}
                      onChange={(e) => handleCategoryCodeChange(e.target.value)}
                      placeholder="1B, 1J, 2A, 2B, 1M, 7A, 1H, 1D"
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">
                      Nama Kategori {unknownCatHint ? "(pilih manual / ketik)" : ""}
                    </label>
                    <input
                      list="sku-category-options"
                      type="text"
                      className="input"
                      value={categoryName}
                      onChange={(e) => setCategoryName(e.target.value)}
                      placeholder="TEE CASUAL PENDEK"
                    />
                    <datalist id="sku-category-options">
                      {Object.entries(SKU_CATEGORY_MAP).map(([c, n]) => (
                        <option key={c} value={n}>
                          {c} — {n}
                        </option>
                      ))}
                    </datalist>
                  </div>
                </div>

                <div className="grid-2">
                  <div className="field-group">
                    <label className="field-label">Kode Warna (3 huruf)</label>
                    <input
                      list="sku-color-codes"
                      type="text"
                      className="input"
                      value={colorCode}
                      onChange={(e) => handleColorCodeChange(e.target.value)}
                      placeholder="WHT, WBK, CKK, BGD, BLK, BLN, HJT, GMS"
                    />
                    <datalist id="sku-color-codes">
                      {Object.entries(SKU_COLOR_MAP).map(([c, n]) => (
                        <option key={c} value={c}>
                          {c} — {n}
                        </option>
                      ))}
                    </datalist>
                  </div>
                  <div className="field-group">
                    <label className="field-label">Nama Warna</label>
                    <input
                      type="text"
                      className="input"
                      value={colorName}
                      onChange={(e) => setColorName(e.target.value)}
                      placeholder="WHITE"
                    />
                  </div>
                </div>

                <div className={isOwner ? "grid-2" : ""}>
                  <div className="field-group">
                    <label className="field-label">Harga Default / Jual (Rp)</label>
                    <input
                      type="number"
                      min={0}
                      className="input tabular"
                      value={hargaDefault}
                      onChange={(e) => setHargaDefault(e.target.value)}
                    />
                  </div>
                  {isOwner && (
                    <div className="field-group">
                      <label className="field-label">Harga Modal (Khusus Owner)</label>
                      <input
                        type="number"
                        min={0}
                        className="input tabular"
                        value={hargaModal}
                        onChange={(e) => setHargaModal(e.target.value)}
                        placeholder="Opsional"
                      />
                    </div>
                  )}
                </div>

                <div className="field-group">
                  <label className="field-label">Varian Ukuran Tersedia</label>
                  <div className="chip-row">
                    {GARMENT_SIZES.map((sz) => (
                      <button
                        key={sz}
                        type="button"
                        className={`chip-btn ${sizes.includes(sz) ? "active" : ""}`}
                        onClick={() => toggleSizeChip(sz)}
                      >
                        {sz}
                      </button>
                    ))}
                  </div>
                </div>

                {/* Product Photo Upload / URL Section */}
                <div className="field-group">
                  <label className="field-label">Foto Produk (Opsional · Maks 800px Otomatis)</label>
                  <div className="photo-upload-box">
                    <ArticlePhotoThumb
                      src={photoUrl.trim() || photoData}
                      alt={articleCode || "Preview foto produk"}
                      size={76}
                    />
                    <div className="photo-upload-controls">
                      <input
                        ref={photoGalleryRef}
                        type="file"
                        accept="image/*"
                        style={{ display: "none" }}
                        onChange={handleSelectPhotoFile}
                      />
                      <input
                        ref={photoCameraRef}
                        type="file"
                        accept="image/*"
                        capture="environment"
                        style={{ display: "none" }}
                        onChange={handleSelectPhotoFile}
                      />
                      <div className="row-gap" style={{ flexWrap: "wrap", gap: 6 }}>
                        <button
                          type="button"
                          className="btn btn-sm"
                          disabled={photoCompressing}
                          onClick={() => photoGalleryRef.current?.click()}
                        >
                          <ImagePlus size={14} />
                          {photoUrl || photoData ? "Ganti dari Galeri" : "Pilih Foto"}
                        </button>
                        <button
                          type="button"
                          className="btn btn-sm btn-indigo"
                          disabled={photoCompressing}
                          onClick={() => photoCameraRef.current?.click()}
                        >
                          <Camera size={14} />
                          Ambil Foto
                        </button>
                        {(photoUrl || photoData) && (
                          <button
                            type="button"
                            className="btn btn-sm btn-soft-danger"
                            disabled={photoCompressing}
                            onClick={handleClearPhoto}
                          >
                            <Trash2 size={13} />
                            Hapus Foto
                          </button>
                        )}
                      </div>

                      <div style={{ position: "relative" }}>
                        <Link2
                          size={14}
                          style={{ position: "absolute", left: 10, top: 12, color: "var(--text-faint)" }}
                        />
                        <input
                          type="url"
                          className="input"
                          style={{ paddingLeft: 32, fontSize: 12.5 }}
                          value={photoUrl}
                          onChange={(e) => {
                            const val = e.target.value;
                            setPhotoUrl(val);
                            if (val.trim()) {
                              setPhotoData("");
                              setPhotoMeta("Sumber: URL eksternal");
                            } else if (!photoData) {
                              setPhotoMeta("");
                            }
                            setPhotoError("");
                          }}
                          placeholder="Atau tempel URL foto https://..."
                        />
                      </div>

                      {photoCompressing && (
                        <div className="muted" style={{ fontSize: 11.5 }}>
                          Mengompres & menyesuaikan ukuran foto (maks 800px)...
                        </div>
                      )}
                      {!photoCompressing && photoMeta && !photoError && (
                        <div className="faint" style={{ fontSize: 11.5 }}>{photoMeta}</div>
                      )}
                      {photoError && (
                        <div style={{ fontSize: 11.5, color: "var(--red)", fontWeight: 600 }}>
                          {photoError}
                        </div>
                      )}
                    </div>
                  </div>
                </div>
              </div>
              <div className="modal-footer">
                <button type="button" className="btn" onClick={() => setFormOpen(false)}>
                  Batal
                </button>
                <button type="submit" className="btn btn-primary" disabled={saving || photoCompressing}>
                  {saving ? "Menyimpan..." : "Simpan Artikel"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Article Detail / Photo Lightbox Modal */}
      {previewArticle && (
        <div
          className="modal-backdrop"
          onClick={() => setPreviewArticle(null)}
          role="dialog"
          aria-modal="true"
          aria-label={`Detail foto ${previewArticle.articleCode}`}
        >
          <div
            className="modal-card"
            style={{ maxWidth: 460 }}
            onClick={(e) => e.stopPropagation()}
          >
            <div className="modal-header">
              <strong style={{ fontFamily: "monospace" }}>
                {previewArticle.articleCode} · {previewArticle.colorName || previewArticle.colorCode || "-"}
              </strong>
              <button
                type="button"
                className="btn-icon"
                onClick={() => setPreviewArticle(null)}
                aria-label="Tutup preview"
              >
                <X size={18} />
              </button>
            </div>
            <div className="modal-body" style={{ alignItems: "center", textAlign: "center" }}>
              <div className="article-photo-preview-frame">
                <img
                  src={resolveArticlePhoto(previewArticle)}
                  alt={previewArticle.namaBarang}
                />
              </div>
              <div style={{ width: "100%", textAlign: "left", display: "flex", flexDirection: "column", gap: 4 }}>
                <strong style={{ fontSize: 15 }}>{previewArticle.namaBarang}</strong>
                <div className="muted" style={{ fontSize: 12.5 }}>
                  Kategori: {previewArticle.categoryCode || "-"} · {previewArticle.categoryName || "-"}
                </div>
                <div className="muted" style={{ fontSize: 12.5 }}>
                  Ukuran: {previewArticle.sizes.join(", ") || "-"}
                </div>
                <div style={{ fontSize: 14, fontWeight: 700, color: "var(--emerald)", marginTop: 2 }}>
                  Harga Default: {formatRupiah(previewArticle.hargaDefault)}
                </div>
              </div>
            </div>
            <div className="modal-footer">
              {canEdit && (
                <button
                  type="button"
                  className="btn"
                  onClick={() => {
                    const target = previewArticle;
                    setPreviewArticle(null);
                    openEditForm(target);
                  }}
                >
                  <Edit3 size={14} />
                  Edit Artikel
                </button>
              )}
              <button type="button" className="btn btn-primary" onClick={() => setPreviewArticle(null)}>
                Tutup
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Import Preview Modal */}
      {importOpen && (
        <div className="modal-backdrop">
          <div className="modal-card wide">
            <div className="modal-header">
              <div>
                <strong style={{ fontSize: 16 }}>Preview Import Master Artikel</strong>
                <div className="muted" style={{ fontSize: 12 }}>
                  File: {importFileName} · {importSummary.total} baris ({importSummary.fresh} baru,{" "}
                  {importSummary.duplicates} duplikat, {importSummary.invalid} error)
                </div>
              </div>
              <button
                type="button"
                className="btn-icon"
                onClick={() => setImportOpen(false)}
                aria-label="Tutup"
              >
                <X size={18} />
              </button>
            </div>
            <div className="modal-body">
              <div className="card-tint row-between">
                <strong style={{ fontSize: 13 }}>Jika kode artikel + warna sudah ada:</strong>
                <div className="chip-row">
                  <button
                    type="button"
                    className={`chip-btn ${conflictMode === "UPDATE" ? "active" : ""}`}
                    onClick={() => setConflictMode("UPDATE")}
                  >
                    Update Data Lama
                  </button>
                  <button
                    type="button"
                    className={`chip-btn ${conflictMode === "SKIP" ? "active-indigo" : ""}`}
                    onClick={() => setConflictMode("SKIP")}
                  >
                    Lewati Duplikat
                  </button>
                </div>
              </div>

              <div className="table-wrap" style={{ maxHeight: 360, overflowY: "auto" }}>
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Baris</th>
                      <th>Kode Artikel</th>
                      <th>Nama Barang</th>
                      <th>Kategori</th>
                      <th>Warna</th>
                      <th className="r">Harga</th>
                      <th>Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    {importRows.slice(0, 200).map((row) => (
                      <tr key={row.rowNumber}>
                        <td className="tabular">{row.rowNumber}</td>
                        <td style={{ fontFamily: "monospace", fontWeight: 700 }}>
                          {row.draft.articleCode || "-"}
                        </td>
                        <td>{row.draft.namaBarang}</td>
                        <td>
                          {row.draft.categoryCode} ({row.draft.categoryName})
                        </td>
                        <td>
                          {row.draft.colorCode} {row.draft.colorName}
                        </td>
                        <td className="r tabular">{formatRupiah(row.draft.hargaDefault)}</td>
                        <td>
                          {row.errors.length > 0 ? (
                            <span className="badge badge-red">{row.errors.join(", ")}</span>
                          ) : row.isDuplicate ? (
                            <span className="badge badge-amber">
                              Duplikat ({conflictMode === "UPDATE" ? "Update" : "Lewati"})
                            </span>
                          ) : (
                            <span className="badge badge-emerald">Baru</span>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
            <div className="modal-footer">
              <button type="button" className="btn" onClick={() => setImportOpen(false)}>
                Batal
              </button>
              <button
                type="button"
                className="btn btn-primary"
                disabled={importing || importSummary.fresh + importSummary.duplicates === 0}
                onClick={handleConfirmImport}
              >
                {importing ? "Mengimpor..." : "Jalankan Import"}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
