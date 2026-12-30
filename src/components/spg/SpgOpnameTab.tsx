import { doc, serverTimestamp, setDoc } from "firebase/firestore";
import {
  Camera,
  CheckCircle2,
  Database,
  Keyboard,
  Minus,
  Plus,
  RotateCcw,
  Save,
} from "lucide-react";
import { useMemo, useState } from "react";
import { firebaseAuth, firestoreDb } from "../../firebase/config";
import type {
  ArticleMaster,
  GarmentSize,
  InventoryOpnameRecord,
  StoreOutlet,
} from "../../types/models";
import { saveArticle } from "../../services/articleRepository";
import { loadCachedOpnames, saveCachedOpnames } from "../../services/inventoryRepository";
import { enqueuePendingSpgArticle } from "../../services/spgArticleQueue";
import { formatNumber, todayDateKey } from "../../utils/formatters";
import { openSkuCameraScanner } from "../../utils/openSkuCameraScanner";
import {
  SPG_IEBE_CATEGORY_MAP,
  SPG_SIZES,
  cleanSpgBarcode,
  describeSpgFirestoreError,
  playScanFeedback,
  resolveSpgSku,
  type SpgResolvedSku,
} from "../../utils/spgSkuHelper";

interface SpgOpnameTabProps {
  ownerUid: string;
  userEmail: string;
  activeStore: StoreOutlet | null;
  articles: ArticleMaster[];
  onArticleAdded: (article: ArticleMaster) => void;
  onOpnameAdded: (record: InventoryOpnameRecord) => void;
  onNotify: (msg: string, kind?: "success" | "error") => void;
}

export function SpgOpnameTab({
  ownerUid,
  userEmail,
  activeStore,
  articles,
  onArticleAdded,
  onOpnameAdded,
  onNotify,
}: SpgOpnameTabProps) {
  const [manualInput, setManualInput] = useState("");
  const [resolved, setResolved] = useState<SpgResolvedSku | null>(null);
  const [qtyText, setQtyText] = useState("1");
  const [selectedSize, setSelectedSize] = useState<GarmentSize>("L");
  const [selectedCategoryCode, setSelectedCategoryCode] = useState("");
  const [selectedColor, setSelectedColor] = useState("");
  const [note, setNote] = useState("");
  const [scanCountNotice, setScanCountNotice] = useState("");
  const [saving, setSaving] = useState(false);
  const [savingNewSku, setSavingNewSku] = useState(false);
  const [savedNewSkuDone, setSavedNewSkuDone] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  const qtyNum = Math.max(0, Math.round(Number(qtyText) || 0));

  const activeCategoryName = useMemo(() => {
    if (selectedCategoryCode && SPG_IEBE_CATEGORY_MAP[selectedCategoryCode]) {
      return SPG_IEBE_CATEGORY_MAP[selectedCategoryCode];
    }
    return resolved?.categoryName || "-";
  }, [selectedCategoryCode, resolved]);

  const applySku = (raw: string, fromCamera: boolean) => {
    const clean = cleanSpgBarcode(raw);
    if (!clean) {
      setErrorMsg("Masukkan atau scan kode barcode SKU terlebih dahulu.");
      return;
    }

    if (fromCamera) {
      playScanFeedback();
    }

    setErrorMsg(null);
    setSuccessMsg(null);

    // Jika SKU yang sama di-scan berulang kali, otomatis tambahkan jumlah Qty (+1)
    if (resolved && resolved.parsed.sku === clean) {
      const next = qtyNum + 1;
      setQtyText(String(next));
      setScanCountNotice(`SKU sama di-scan ulang → Qty otomatis +1 (total ${formatNumber(next)} pcs)`);
      return;
    }

    const res = resolveSpgSku(clean, articles);
    setResolved(res);
    setManualInput(clean);
    setSelectedSize(res.size);
    setSelectedCategoryCode(res.categoryCode);
    setSelectedColor(res.colorName === "-" ? "" : res.colorName);
    setQtyText("1");
    setSavedNewSkuDone(false);
    setScanCountNotice("");
  };

  const handleOpenCamera = () => {
    setErrorMsg(null);
    setSuccessMsg(null);
    openSkuCameraScanner({
      title: "Scan Barcode · Stok Opname",
      autoEnter: false,
      onDetected: (sku) => {
        applySku(sku, true);
      },
      onError: (msg) => {
        setErrorMsg(msg);
        onNotify(msg, "error");
      },
    });
  };

  const handleManualSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    applySku(manualInput, false);
  };

  const adjustQty = (delta: number) => {
    const next = Math.max(0, qtyNum + delta);
    setQtyText(String(next));
    setScanCountNotice("");
  };

  const handleReset = () => {
    setResolved(null);
    setManualInput("");
    setQtyText("1");
    setSelectedCategoryCode("");
    setSelectedColor("");
    setNote("");
    setScanCountNotice("");
    setSavedNewSkuDone(false);
    setErrorMsg(null);
    setSuccessMsg(null);
  };

  const handleQuickSaveNewArticle = async () => {
    if (!resolved) return;
    if (resolved.parsed.isNumericOnly || !resolved.articleCode) {
      setErrorMsg("Barcode angka tanpa pola artikel. Ketik kode SKU huruf+angka secara manual untuk menyimpan artikel baru.");
      return;
    }
    setSavingNewSku(true);
    setErrorMsg(null);
    try {
      const catCode = selectedCategoryCode || resolved.categoryCode || "";
      const catName =
        (catCode && SPG_IEBE_CATEGORY_MAP[catCode]) || resolved.categoryName || catCode;
      const colorCode = resolved.colorCode || "";
      const colorName = selectedColor.trim().toUpperCase() || resolved.colorName || colorCode;

      const res = await saveArticle(ownerUid, false, {
        articleCode: resolved.articleCode,
        namaBarang: catName || resolved.articleCode,
        categoryCode: catCode,
        categoryName: catName,
        colorCode,
        colorName: colorName === "-" ? "" : colorName,
        hargaDefault: 0,
        sizes: [selectedSize],
        archived: false,
        needsReview: true,
        source: "AUTO_SKU",
      });

      onArticleAdded(res.article);
      setSavedNewSkuDone(true);

      if (res.mode === "FIRESTORE") {
        setSuccessMsg(`SKU baru ${res.article.articleCode} tersimpan ke database artikel.`);
        onNotify(`SKU baru ${res.article.articleCode} berhasil disimpan.`, "success");
      } else {
        enqueuePendingSpgArticle(ownerUid, {
          rawSku: resolved.parsed.sku,
          articleCode: resolved.articleCode,
          categoryCode: catCode,
          categoryName: catName,
          colorCode,
          colorName: colorName === "-" ? "" : colorName,
          namaBarang: catName || resolved.articleCode,
          hargaDefault: 0,
          size: selectedSize,
          source: "AUTO_SKU",
          needsReview: true,
        });
        const msg = `SKU ${res.article.articleCode} disimpan ke antrean lokal (menunggu sinkron Admin/SPV).`;
        setSuccessMsg(msg);
        onNotify(msg, "success");
      }
    } catch (err) {
      const msg = describeSpgFirestoreError(err);
      setErrorMsg(msg);
      onNotify(msg, "error");
    } finally {
      setSavingNewSku(false);
    }
  };

  const handleSaveOpname = async () => {
    if (!activeStore) {
      setErrorMsg("Belum ada toko yang ditetapkan untuk akun SPG ini. Hubungi Admin.");
      return;
    }
    if (!resolved) {
      setErrorMsg("Scan atau masukkan kode SKU terlebih dahulu.");
      return;
    }

    setSaving(true);
    setErrorMsg(null);
    setSuccessMsg(null);

    const actorEmail = (firebaseAuth.currentUser?.email ?? userEmail ?? "")
      .trim()
      .toLowerCase()
      .slice(0, 120);
    const articleCode = (resolved.articleCode || resolved.parsed.sku).trim().toUpperCase().slice(0, 80);
    const fullSku = resolved.parsed.sku.slice(0, 80) || articleCode;
    const catCode = (selectedCategoryCode || resolved.categoryCode || "").toUpperCase().slice(0, 16);
    const colCode = (resolved.colorCode || "").toUpperCase().slice(0, 16);
    const nowMs = Date.now();
    const id = `opn_${nowMs}_${Math.random().toString(36).slice(2, 7)}`;
    const dateKey = todayDateKey();
    const reason = [activeCategoryName !== "-" ? activeCategoryName : "", note.trim()]
      .filter(Boolean)
      .join(" · ")
      .slice(0, 240);

    const record: InventoryOpnameRecord = {
      id,
      userId: ownerUid,
      locationType: "STORE",
      storeId: activeStore.id,
      storeName: activeStore.name.slice(0, 60),
      dateKey,
      sku: fullSku,
      articleCode,
      categoryCode: catCode,
      colorCode: colCode,
      size: selectedSize,
      systemQty: 0,
      actualQty: qtyNum,
      variance: qtyNum,
      reason,
      actorEmail,
      createdAtMs: nowMs,
      updatedAtMs: nowMs,
    };

    try {
      await setDoc(doc(firestoreDb, "users", ownerUid, "inventory_opnames", id), {
        userId: ownerUid,
        locationType: "STORE",
        storeId: record.storeId,
        storeName: record.storeName,
        dateKey: record.dateKey,
        sku: record.sku,
        articleCode: record.articleCode,
        categoryCode: record.categoryCode,
        colorCode: record.colorCode,
        size: record.size,
        systemQty: 0,
        actualQty: record.actualQty,
        variance: record.actualQty,
        reason: record.reason,
        actorEmail: record.actorEmail,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });

      const nextCache = [record, ...loadCachedOpnames(ownerUid).filter((x) => x.id !== id)];
      saveCachedOpnames(ownerUid, nextCache);
      onOpnameAdded(record);

      const doneMsg = `Opname tersimpan ke Firestore: ${record.sku} (${selectedSize}) = ${formatNumber(qtyNum)} pcs`;
      setSuccessMsg(doneMsg);
      onNotify(doneMsg, "success");
      setScanCountNotice("");
      setNote("");
    } catch (err) {
      const nextCache = [record, ...loadCachedOpnames(ownerUid).filter((x) => x.id !== id)];
      saveCachedOpnames(ownerUid, nextCache);
      onOpnameAdded(record);

      const msg = describeSpgFirestoreError(err);
      setErrorMsg(msg);
      onNotify(msg, "error");
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="spg-tab-stack">
      {/* Big Camera Scan Button */}
      <button
        type="button"
        className="spg-scan-hero-btn spg-scan-hero-indigo spg-noselect"
        onClick={handleOpenCamera}
      >
        <Camera size={28} />
        <span>Scan Barcode (Kamera)</span>
      </button>

      {/* Manual SKU Input */}
      <form className="spg-manual-form" onSubmit={handleManualSubmit}>
        <div className="spg-manual-input-wrap">
          <Keyboard size={16} className="spg-manual-icon" />
          <input
            type="text"
            className="input spg-manual-input"
            value={manualInput}
            onChange={(e) => setManualInput(e.target.value.toUpperCase())}
            placeholder="Input SKU manual (mis. A1BP8006WHTM)..."
            autoCapitalize="characters"
            autoCorrect="off"
          />
        </div>
        <button type="submit" className="btn btn-indigo spg-noselect spg-manual-btn">
          Cek SKU
        </button>
      </form>

      {errorMsg && <div className="banner banner-red spg-inline-banner">{errorMsg}</div>}
      {successMsg && <div className="banner banner-emerald spg-inline-banner">{successMsg}</div>}

      {resolved ? (
        <section className="spg-card spg-result-card">
          <div className="spg-section-head">
            <div style={{ minWidth: 0 }}>
              <div className="spg-sku-code spg-mono">{resolved.parsed.sku}</div>
              <div className="spg-sku-sub">
                {activeCategoryName}
                {selectedColor ? ` · ${selectedColor}` : ""} · Size {selectedSize}
              </div>
            </div>
            <span
              className={`badge ${
                resolved.existsInDatabase || savedNewSkuDone ? "badge-emerald" : "badge-amber"
              }`}
            >
              {resolved.existsInDatabase || savedNewSkuDone ? "Ada di Database" : "SKU Baru"}
            </span>
          </div>

          {scanCountNotice && (
            <div className="banner banner-indigo spg-inline-banner" style={{ fontSize: 12 }}>
              {scanCountNotice}
            </div>
          )}

          <div className="spg-info-grid">
            <div className="spg-info-cell">
              <span className="spg-info-label">Kode SKU</span>
              <span className="spg-info-val spg-mono">
                {resolved.articleCode || resolved.parsed.sku}
              </span>
            </div>
            <div className="spg-info-cell">
              <span className="spg-info-label">Kategori IE-BE</span>
              {resolved.existsInDatabase ? (
                <span className="spg-info-val">{activeCategoryName}</span>
              ) : (
                <select
                  className="select spg-compact-select"
                  value={selectedCategoryCode}
                  onChange={(e) => setSelectedCategoryCode(e.target.value)}
                >
                  <option value="">Pilih kategori...</option>
                  {Object.entries(SPG_IEBE_CATEGORY_MAP).map(([code, name]) => (
                    <option key={code} value={code}>
                      {code} — {name}
                    </option>
                  ))}
                </select>
              )}
            </div>
            <div className="spg-info-cell">
              <span className="spg-info-label">Warna</span>
              {resolved.existsInDatabase ? (
                <span className="spg-info-val">{selectedColor || "-"}</span>
              ) : (
                <input
                  type="text"
                  className="input spg-compact-input"
                  value={selectedColor}
                  onChange={(e) => setSelectedColor(e.target.value.toUpperCase())}
                  placeholder="Mis. WHITE"
                />
              )}
            </div>
            <div className="spg-info-cell">
              <span className="spg-info-label">Ukuran</span>
              <select
                className="select spg-compact-select"
                value={selectedSize}
                onChange={(e) => setSelectedSize(e.target.value as GarmentSize)}
              >
                {SPG_SIZES.map((sz) => (
                  <option key={sz} value={sz}>
                    {sz}
                  </option>
                ))}
              </select>
            </div>
          </div>

          {!resolved.existsInDatabase && !savedNewSkuDone && !resolved.parsed.isNumericOnly && (
            <div className="spg-new-sku-box">
              <div style={{ fontSize: 12.5, lineHeight: 1.35 }}>
                <strong>SKU belum ada di database artikel.</strong> Simpan cepat agar bisa dipilih
                saat opname & laporan berikutnya.
              </div>
              <button
                type="button"
                className="btn btn-sm btn-indigo spg-noselect"
                disabled={savingNewSku}
                onClick={() => void handleQuickSaveNewArticle()}
              >
                <Database size={14} />
                {savingNewSku ? "Menyimpan..." : "Simpan SKU Baru"}
              </button>
            </div>
          )}

          {savedNewSkuDone && (
            <div className="spg-inline-ok">
              <CheckCircle2 size={15} />
              <span>SKU baru sudah tersimpan / masuk antrean database artikel.</span>
            </div>
          )}

          <div className="spg-qty-block">
            <label className="spg-qty-label" htmlFor="spg-opname-qty">
              Qty Stok Fisik (scan ulang = +1 otomatis)
            </label>
            <div className="spg-stepper">
              <button
                type="button"
                className="spg-stepper-btn spg-noselect"
                aria-label="Kurangi Qty Fisik"
                onClick={() => adjustQty(-1)}
              >
                <Minus size={22} />
              </button>
              <input
                id="spg-opname-qty"
                type="number"
                inputMode="numeric"
                min={0}
                className="spg-stepper-input tabular"
                value={qtyText}
                onChange={(e) => {
                  setQtyText(e.target.value);
                  setScanCountNotice("");
                }}
              />
              <button
                type="button"
                className="spg-stepper-btn spg-stepper-plus spg-noselect"
                aria-label="Tambah Qty Fisik"
                onClick={() => adjustQty(1)}
              >
                <Plus size={22} />
              </button>
            </div>
          </div>

          <div className="field-group">
            <label className="field-label" htmlFor="spg-opname-note">
              Catatan Rak / Kondisi (Opsional)
            </label>
            <input
              id="spg-opname-note"
              type="text"
              className="input"
              value={note}
              onChange={(e) => setNote(e.target.value)}
              placeholder="Mis. Rak depan / hitung ulang shift sore..."
            />
          </div>

          <div className="spg-action-row">
            <button
              type="button"
              className="btn spg-noselect spg-btn-reset"
              disabled={saving}
              onClick={handleReset}
            >
              <RotateCcw size={16} />
              Reset
            </button>
            <button
              type="button"
              className="btn btn-indigo spg-noselect spg-btn-save"
              disabled={saving}
              onClick={() => void handleSaveOpname()}
            >
              <Save size={18} />
              {saving ? "Menyimpan..." : "Simpan Opname"}
            </button>
          </div>
        </section>
      ) : (
        <div className="spg-card spg-guide-card">
          <strong>Siap Scan Stok Opname</strong>
          <div className="muted" style={{ fontSize: 13 }}>
            Scan barcode untuk menampilkan SKU, kategori IE-BE, dan ukuran. Scan ulang SKU yang sama
            akan menambah Qty (+1), atau ketik langsung angka total fisiknya.
          </div>
          <div className="spg-cat-chips">
            {Object.entries(SPG_IEBE_CATEGORY_MAP).map(([code, name]) => (
              <span key={code} className="badge badge-neutral">
                {code}: {name}
              </span>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
