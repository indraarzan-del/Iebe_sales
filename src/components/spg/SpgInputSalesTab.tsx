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
import { useMemo, useRef, useState } from "react";
import type { ArticleMaster, GarmentSize, StoreOutlet } from "../../types/models";
import { defaultDiscountSchemes } from "../../types/models";
import { saveArticle } from "../../services/articleRepository";
import { saveDailySalesBatch } from "../../services/kasirRepository";
import { enqueuePendingSpgArticle } from "../../services/spgArticleQueue";
import { formatNumber, formatRupiah, todayDateKey } from "../../utils/formatters";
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

interface SpgInputSalesTabProps {
  ownerUid: string;
  userEmail: string;
  displayName: string;
  activeStore: StoreOutlet | null;
  articles: ArticleMaster[];
  onArticleAdded: (article: ArticleMaster) => void;
  onNotify: (msg: string, kind?: "success" | "error") => void;
}

export function SpgInputSalesTab({
  ownerUid,
  userEmail,
  displayName,
  activeStore,
  articles,
  onArticleAdded,
  onNotify,
}: SpgInputSalesTabProps) {
  const [manualInput, setManualInput] = useState("");
  const [resolved, setResolved] = useState<SpgResolvedSku | null>(null);
  const [qtyText, setQtyText] = useState("1");
  const [priceText, setPriceText] = useState("");
  const [selectedSize, setSelectedSize] = useState<GarmentSize>("L");
  const [selectedCategoryCode, setSelectedCategoryCode] = useState("");
  const [selectedColor, setSelectedColor] = useState("");
  const [saving, setSaving] = useState(false);
  const [savingNewSku, setSavingNewSku] = useState(false);
  const [savedNewSkuDone, setSavedNewSkuDone] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  const manualInputRef = useRef<HTMLInputElement | null>(null);

  const qtyNum = Math.max(0, Math.round(Number(qtyText) || 0));
  const priceNum = Math.max(0, Math.round(Number(priceText) || 0));
  const subtotal = qtyNum * priceNum;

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
    setSavedNewSkuDone(false);

    // Jika scan ulang SKU yang sama, tambah Qty otomatis (+1)
    if (resolved && resolved.parsed.sku === clean) {
      const next = Math.max(1, qtyNum) + 1;
      setQtyText(String(next));
      setSuccessMsg(`Scan ulang ${clean} · Qty ditambah jadi ${next} pcs.`);
      return;
    }

    const res = resolveSpgSku(clean, articles);
    setResolved(res);
    setManualInput(clean);
    setSelectedSize(res.size);
    setSelectedCategoryCode(res.categoryCode);
    setSelectedColor(res.colorName === "-" ? "" : res.colorName);
    setQtyText("1");
    setPriceText(res.unitPrice > 0 ? String(res.unitPrice) : "");
  };

  const handleOpenCamera = () => {
    setErrorMsg(null);
    setSuccessMsg(null);
    openSkuCameraScanner({
      title: "Scan Barcode · Input Sales",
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
    const next = Math.max(1, qtyNum + delta);
    setQtyText(String(next));
  };

  const handleReset = () => {
    setResolved(null);
    setManualInput("");
    setQtyText("1");
    setPriceText("");
    setSelectedCategoryCode("");
    setSelectedColor("");
    setSavedNewSkuDone(false);
    setErrorMsg(null);
    setSuccessMsg(null);
  };

  const handleQuickSaveNewArticle = async () => {
    if (!resolved) return;
    if (resolved.parsed.isNumericOnly || !resolved.articleCode) {
      setErrorMsg("Barcode hanya berisi angka tanpa pola kode artikel. Ketik kode SKU huruf+angka secara manual untuk menyimpan artikel baru.");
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
        hargaDefault: priceNum,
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
          hargaDefault: priceNum,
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

  const handleSaveSales = async () => {
    if (!activeStore) {
      setErrorMsg("Belum ada toko yang ditetapkan untuk akun SPG ini. Hubungi Admin.");
      return;
    }
    if (!resolved) {
      setErrorMsg("Scan atau masukkan kode SKU terlebih dahulu.");
      return;
    }
    if (qtyNum < 1) {
      setErrorMsg("Qty Terjual minimal 1 pcs.");
      return;
    }

    setSaving(true);
    setErrorMsg(null);
    setSuccessMsg(null);

    try {
      const displaySku = resolved.articleCode || resolved.parsed.sku;
      const catCode = selectedCategoryCode || resolved.categoryCode;
      const catLabel = activeCategoryName && activeCategoryName !== "-"
        ? catCode
          ? `[${catCode}] ${activeCategoryName}`
          : activeCategoryName
        : "";
      const noteParts = [catLabel, `SPG: ${displayName || userEmail}`].filter(Boolean);

      const normalScheme = defaultDiscountSchemes(ownerUid)[0];
      await saveDailySalesBatch(ownerUid, {
        channel: activeStore.channel,
        storeId: activeStore.id,
        storeName: activeStore.name,
        spgName: displayName || activeStore.spgName || userEmail,
        dateKey: todayDateKey(),
        status: "ACTUAL",
        note: noteParts.join(" · "),
        items: [
          {
            id: `spg_${Date.now()}`,
            category: "COUNTER",
            bucket: "REGULAR",
            scheme: normalScheme,
            qtyText: String(qtyNum),
            priceText: String(priceNum),
            sku: displaySku,
            rawBarcode: resolved.parsed.sku,
            articleCode: displaySku,
            colorName: selectedColor.trim().toUpperCase() || "",
            size: selectedSize,
          },
        ],
      });

      const doneMsg = `Sales tersimpan: ${displaySku} (${selectedSize}) × ${formatNumber(qtyNum)} pcs`;
      setSuccessMsg(doneMsg);
      onNotify(doneMsg, "success");
      setResolved(null);
      setManualInput("");
      setQtyText("1");
      setPriceText("");
      setSavedNewSkuDone(false);
    } catch (err) {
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
        className="spg-scan-hero-btn spg-noselect"
        onClick={handleOpenCamera}
      >
        <Camera size={28} />
        <span>Scan Barcode (Kamera)</span>
      </button>

      {/* Manual SKU Input fallback */}
      <form className="spg-manual-form" onSubmit={handleManualSubmit}>
        <div className="spg-manual-input-wrap">
          <Keyboard size={16} className="spg-manual-icon" />
          <input
            ref={manualInputRef}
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

      {/* Scanned Result Summary Card */}
      {resolved ? (
        <section className="spg-card spg-result-card">
          <div className="spg-section-head">
            <div style={{ minWidth: 0 }}>
              <div className="spg-sku-code spg-mono">
                {resolved.articleCode || resolved.parsed.sku}
              </div>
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

          {/* Info Grid */}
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

          {/* Quick Save Unknown SKU to Article Database */}
          {!resolved.existsInDatabase && !savedNewSkuDone && !resolved.parsed.isNumericOnly && (
            <div className="spg-new-sku-box">
              <div style={{ fontSize: 12.5, lineHeight: 1.35 }}>
                <strong>SKU belum terdaftar di database artikel.</strong> Simpan cepat agar terdata
                otomatis di Master Artikel.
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

          {/* Finger-friendly Qty Terjual Control */}
          <div className="spg-qty-block">
            <label className="spg-qty-label" htmlFor="spg-sales-qty">
              Qty Terjual (pcs)
            </label>
            <div className="spg-stepper">
              <button
                type="button"
                className="spg-stepper-btn spg-noselect"
                aria-label="Kurangi Qty"
                onClick={() => adjustQty(-1)}
              >
                <Minus size={22} />
              </button>
              <input
                id="spg-sales-qty"
                type="number"
                inputMode="numeric"
                min={1}
                className="spg-stepper-input tabular"
                value={qtyText}
                onChange={(e) => setQtyText(e.target.value)}
              />
              <button
                type="button"
                className="spg-stepper-btn spg-stepper-plus spg-noselect"
                aria-label="Tambah Qty"
                onClick={() => adjustQty(1)}
              >
                <Plus size={22} />
              </button>
            </div>
          </div>

          {/* Optional price (auto-filled from Master SKU if available) */}
          <div className="field-group">
            <label className="field-label" htmlFor="spg-sales-price">
              Harga Satuan (Rp) {resolved.unitPrice > 0 ? "· Dari Master SKU" : "· Opsional"}
            </label>
            <input
              id="spg-sales-price"
              type="number"
              inputMode="numeric"
              min={0}
              className="input tabular"
              value={priceText}
              onChange={(e) => setPriceText(e.target.value)}
              placeholder="0 (opsional bila belum ada harga)"
            />
            {subtotal > 0 && (
              <div className="faint tabular" style={{ fontSize: 12, marginTop: 2 }}>
                Estimasi total: <strong style={{ color: "var(--emerald)" }}>{formatRupiah(subtotal)}</strong>
              </div>
            )}
          </div>

          {/* Actions */}
          <div className="spg-action-row">
            <button
              type="button"
              className="btn spg-noselect spg-btn-reset"
              disabled={saving}
              onClick={handleReset}
            >
              <RotateCcw size={16} />
              Ulang
            </button>
            <button
              type="button"
              className="btn btn-primary spg-noselect spg-btn-save"
              disabled={saving || qtyNum < 1}
              onClick={() => void handleSaveSales()}
            >
              <Save size={18} />
              {saving ? "Menyimpan..." : "Simpan Sales"}
            </button>
          </div>
        </section>
      ) : (
        <div className="spg-card spg-guide-card">
          <strong>Siap Scan Penjualan</strong>
          <div className="muted" style={{ fontSize: 13 }}>
            Tekan <strong>Scan Barcode (Kamera)</strong> atau ketik kode SKU secara manual di atas
            untuk menampilkan kategori IE-BE, warna, ukuran, dan input Qty terjual.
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
