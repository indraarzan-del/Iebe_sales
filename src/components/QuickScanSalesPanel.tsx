import { Lock, Minus, Plus, RotateCcw, Save, SlidersHorizontal, Sparkles } from "lucide-react";
import { useMemo, useRef, useState } from "react";
import type {
  ArticleMaster,
  DailySaleItemDraft,
  DiscountScheme,
  ProductCategory,
  WorkspaceRole,
} from "../types/models";
import {
  GARMENT_SIZES,
  computeSchemeDiscountAmount,
  computeSchemeEffectivePercent,
  computeSchemeNetAmount,
  productCategoryDefaultBucket,
  productCategoryLabel,
} from "../types/models";
import { formatNumber, formatRupiah, parseLongInput } from "../utils/formatters";
import { findArticleForSku, parseSkuCode } from "../utils/skuParser";
import { BarcodeScannerBar } from "./BarcodeScannerBar";

interface QuickScanSalesPanelProps {
  role: WorkspaceRole;
  articles: ArticleMaster[];
  availableSchemes: DiscountScheme[];
  defaultScheme: DiscountScheme;
  saving: boolean;
  onQuickSave: (draft: DailySaleItemDraft, itemNote?: string) => Promise<boolean>;
  onNotify: (msg: string, kind?: "success" | "error") => void;
}

interface ActiveScanSnapshot {
  sku: string;
  articleCode: string;
  categoryCode: string;
  categoryName: string;
  colorName: string;
  size: string;
  priceText: string;
  qtyText: string;
  schemeId: string;
  salesCategory: ProductCategory;
}

export function QuickScanSalesPanel({
  role,
  articles,
  availableSchemes,
  defaultScheme,
  saving,
  onQuickSave,
  onNotify,
}: QuickScanSalesPanelProps) {
  const [rawSku, setRawSku] = useState("");
  const [articleCode, setArticleCode] = useState("");
  const [categoryCode, setCategoryCode] = useState("");
  const [categoryName, setCategoryName] = useState("");
  const [colorName, setColorName] = useState("");
  const [size, setSize] = useState("");
  const [priceText, setPriceText] = useState("");
  const [qtyText, setQtyText] = useState("1");
  const [schemeId, setSchemeId] = useState(defaultScheme.id);
  const [salesCategory, setSalesCategory] = useState<ProductCategory>("COUNTER");
  const [itemNote, setItemNote] = useState("");
  const [showDetails, setShowDetails] = useState(false);
  const [lastScanLabel, setLastScanLabel] = useState("");
  const [undoSnapshot, setUndoSnapshot] = useState<ActiveScanSnapshot | null>(null);
  const [scannerFocusTick, setScannerFocusTick] = useState(0);

  const qtyInputRef = useRef<HTMLInputElement | null>(null);

  const matchedArticle = useMemo(
    () => (rawSku.trim() ? findArticleForSku(rawSku, articles) : null),
    [rawSku, articles]
  );
  const parsedSku = useMemo(() => parseSkuCode(rawSku), [rawSku]);

  const masterPrice = matchedArticle?.hargaDefault ?? 0;
  const isPriceLocked = Boolean(matchedArticle && masterPrice > 0 && role === "SPG");

  const activeScheme = useMemo(
    () => availableSchemes.find((s) => s.id === schemeId) ?? defaultScheme,
    [availableSchemes, schemeId, defaultScheme]
  );

  const qtyNum = parseLongInput(qtyText, 10_000_000);
  const priceNum = parseLongInput(priceText, 100_000_000_000);
  const subtotal = qtyNum * priceNum;
  const discountAmount = computeSchemeDiscountAmount(
    subtotal,
    activeScheme.firstPct,
    activeScheme.secondPct
  );
  const netto = computeSchemeNetAmount(
    subtotal,
    activeScheme.firstPct,
    activeScheme.secondPct
  );
  const effPct = computeSchemeEffectivePercent(
    activeScheme.firstPct,
    activeScheme.secondPct
  );

  const captureSnapshot = (): ActiveScanSnapshot => ({
    sku: rawSku,
    articleCode,
    categoryCode,
    categoryName,
    colorName,
    size,
    priceText,
    qtyText,
    schemeId,
    salesCategory,
  });

  const resetForNextScan = (refocusScanner = true) => {
    setRawSku("");
    setArticleCode("");
    setCategoryCode("");
    setCategoryName("");
    setColorName("");
    setSize("");
    setPriceText("");
    setQtyText("1");
    setSchemeId(defaultScheme.id);
    setSalesCategory("COUNTER");
    setItemNote("");
    setShowDetails(false);
    setUndoSnapshot(null);
    if (refocusScanner) {
      setScannerFocusTick((t) => t + 1);
    }
  };

  const handleScan = (incoming: string) => {
    const clean = incoming.trim().toUpperCase().replace(/\s+/g, "");
    if (!clean) return;

    setUndoSnapshot(captureSnapshot());

    // Scanning the exact same SKU again increments Qty quickly
    if (rawSku && rawSku.toUpperCase() === clean) {
      const nextQty = Math.min(10_000_000, Math.max(1, qtyNum) + 1);
      setQtyText(String(nextQty));
      setLastScanLabel(`${clean} (+1 → ${nextQty} pcs)`);
      return;
    }

    const parsed = parseSkuCode(clean);
    const matched = findArticleForSku(clean, articles);

    const nextArticleCode = matched?.articleCode || parsed.articleCode || clean;
    const nextCatCode = matched?.categoryCode || parsed.categoryCode || "";
    const nextCatName =
      matched?.categoryName || parsed.categoryName || parsed.categoryCode || "";
    const nextColor =
      matched?.colorName || parsed.colorName || parsed.colorCode || "";
    const nextSize = parsed.size || "";
    const nextPrice =
      matched && matched.hargaDefault > 0 ? String(matched.hargaDefault) : "";

    setRawSku(clean);
    setArticleCode(nextArticleCode);
    setCategoryCode(nextCatCode);
    setCategoryName(nextCatName);
    setColorName(nextColor);
    setSize(nextSize);
    setPriceText(nextPrice);
    setQtyText("1");
    setSchemeId(defaultScheme.id);
    setLastScanLabel(
      `${nextArticleCode}${nextSize ? ` · ${nextSize}` : ""}${
        matched ? " (Master)" : " (Parser)"
      }`
    );

    if (!matched || matched.hargaDefault <= 0) {
      onNotify(
        matched
          ? `SKU ${nextArticleCode} ditemukan tapi harga belum diisi. Masukkan harga sekali jalan.`
          : `SKU baru ${nextArticleCode} diparse otomatis. Lengkapi harga lalu simpan.`,
        "success"
      );
    }

    // Focus Qty field immediately after scanning a new SKU
    setTimeout(() => {
      qtyInputRef.current?.focus();
      qtyInputRef.current?.select();
    }, 30);
  };

  const handleUndo = () => {
    if (!undoSnapshot) return;
    setRawSku(undoSnapshot.sku);
    setArticleCode(undoSnapshot.articleCode);
    setCategoryCode(undoSnapshot.categoryCode);
    setCategoryName(undoSnapshot.categoryName);
    setColorName(undoSnapshot.colorName);
    setSize(undoSnapshot.size);
    setPriceText(undoSnapshot.priceText);
    setQtyText(undoSnapshot.qtyText);
    setSchemeId(undoSnapshot.schemeId);
    setSalesCategory(undoSnapshot.salesCategory);
    setUndoSnapshot(null);
    setLastScanLabel("Scan terakhir dibatalkan");
  };

  const adjustQty = (delta: number) => {
    const next = Math.max(1, Math.min(10_000_000, (qtyNum || 0) + delta));
    setQtyText(String(next));
  };

  const handleSaveAndContinue = async () => {
    if (!rawSku.trim()) {
      onNotify("Scan atau masukkan SKU terlebih dahulu.", "error");
      setScannerFocusTick((t) => t + 1);
      return;
    }
    if (qtyNum < 1) {
      onNotify("Qty minimal 1 pcs.", "error");
      qtyInputRef.current?.focus();
      return;
    }
    if (priceNum <= 0) {
      onNotify("Masukkan harga satuan untuk SKU ini terlebih dahulu.", "error");
      return;
    }

    const draft: DailySaleItemDraft = {
      id: `${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
      category: salesCategory,
      bucket: productCategoryDefaultBucket(salesCategory),
      scheme: activeScheme,
      qtyText: String(qtyNum),
      priceText: String(priceNum),
      sku: rawSku.trim().toUpperCase(),
      articleCode: articleCode || parsedSku.articleCode,
      colorName: colorName.trim(),
      size: size.trim(),
    };

    const ok = await onQuickSave(draft, itemNote.trim());
    if (ok) {
      resetForNextScan(true);
    }
  };

  // Single-line compact readout string
  const summaryParts = [
    articleCode || parsedSku.articleCode || rawSku,
    categoryName || (categoryCode ? categoryCode : ""),
    colorName,
    size,
    priceNum > 0 ? formatRupiah(priceNum) : "",
  ].filter(Boolean);

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 12 }}>
      <BarcodeScannerBar
        compact
        focusSignal={scannerFocusTick}
        onScan={handleScan}
        onUndo={handleUndo}
        canUndo={Boolean(undoSnapshot)}
        lastScanLabel={lastScanLabel}
        placeholder="Scan barcode SKU lalu Enter (mis. A1BP8006WHTM)..."
      />

      {/* 1-Line Compact Readout */}
      <div
        className="card-tint"
        style={{
          padding: "8px 12px",
          display: "flex",
          alignItems: "center",
          justifyContent: "space-between",
          gap: 8,
          minHeight: 42,
        }}
      >
        {rawSku ? (
          <div
            style={{
              display: "flex",
              alignItems: "center",
              gap: 6,
              minWidth: 0,
              flex: 1,
              overflow: "hidden",
            }}
          >
            <span
              className={`badge ${matchedArticle ? "badge-emerald" : "badge-indigo"}`}
              style={{ flexShrink: 0, padding: "2px 7px", fontSize: 10.5 }}
            >
              <Sparkles size={10} />
              {matchedArticle ? "Master" : "Parser"}
            </span>
            <span
              style={{
                fontSize: 12.5,
                fontWeight: 700,
                whiteSpace: "nowrap",
                overflow: "hidden",
                textOverflow: "ellipsis",
                minWidth: 0,
              }}
              title={summaryParts.join(" · ")}
            >
              {summaryParts.join(" · ")}
            </span>
          </div>
        ) : (
          <span className="muted" style={{ fontSize: 12.5 }}>
            Belum ada barcode — arahkan scanner / kamera untuk auto-isi.
          </span>
        )}

        {rawSku && (
          <button
            type="button"
            className="btn btn-sm"
            style={{ flexShrink: 0, minHeight: 32, padding: "4px 9px", fontSize: 11.5 }}
            onClick={() => setShowDetails((v) => !v)}
          >
            <SlidersHorizontal size={12} />
            {showDetails ? "Tutup" : "Ubah"}
          </button>
        )}
      </div>

      {/* Minimal SPG Input: Qty, Harga (role-aware), Diskon */}
      <div className="sku-item-card" style={{ gap: 12 }}>
        <div className="grid-2" style={{ gap: 10 }}>
          <div className="field-group">
            <label className="field-label" htmlFor="quick-scan-qty">
              Qty (pcs)
            </label>
            <div style={{ display: "flex", gap: 6, alignItems: "center" }}>
              <button
                type="button"
                className="btn"
                style={{ minWidth: 44, minHeight: 44, padding: 0 }}
                aria-label="Kurangi Qty"
                onClick={() => adjustQty(-1)}
              >
                <Minus size={16} />
              </button>
              <input
                ref={qtyInputRef}
                id="quick-scan-qty"
                type="number"
                inputMode="numeric"
                min={1}
                className="input tabular"
                style={{ textAlign: "center", fontWeight: 800, fontSize: 17, minHeight: 44 }}
                value={qtyText}
                onChange={(e) => setQtyText(e.target.value)}
              />
              <button
                type="button"
                className="btn"
                style={{ minWidth: 44, minHeight: 44, padding: 0 }}
                aria-label="Tambah Qty"
                onClick={() => adjustQty(1)}
              >
                <Plus size={16} />
              </button>
            </div>
          </div>

          <div className="field-group">
            <label
              className="field-label"
              htmlFor="quick-scan-price"
              style={{ display: "flex", alignItems: "center", gap: 5 }}
            >
              <span>Harga Satuan (Rp)</span>
              {isPriceLocked && (
                <span
                  className="badge badge-neutral"
                  style={{ fontSize: 10, padding: "1px 6px", gap: 3 }}
                >
                  <Lock size={9} />
                  Master
                </span>
              )}
            </label>
            <input
              id="quick-scan-price"
              type="number"
              inputMode="numeric"
              min={0}
              readOnly={isPriceLocked}
              className="input tabular"
              style={{
                minHeight: 44,
                fontWeight: 700,
                background: isPriceLocked ? "var(--bg-subtle)" : undefined,
                opacity: isPriceLocked ? 0.9 : 1,
                cursor: isPriceLocked ? "not-allowed" : undefined,
              }}
              value={priceText}
              onChange={(e) => {
                if (!isPriceLocked) setPriceText(e.target.value);
              }}
              placeholder={
                rawSku
                  ? "Isi harga sekali jalan"
                  : "Auto dari Master SKU"
              }
            />
          </div>
        </div>

        {/* Diskon (Default 0% / Normal) */}
        <div className="field-group">
          <div className="row-between" style={{ gap: 6 }}>
            <label className="field-label" style={{ margin: 0 }}>
              Diskon (default 0%)
            </label>
            {discountAmount > 0 && (
              <span className="badge badge-amber" style={{ fontSize: 10.5, padding: "1px 7px" }}>
                Hemat {effPct.toFixed(0)}% · -{formatRupiah(discountAmount)}
              </span>
            )}
          </div>
          <div className="chip-row">
            {availableSchemes.map((sch) => (
              <button
                key={sch.id}
                type="button"
                className={`chip-btn ${activeScheme.id === sch.id ? "active" : ""}`}
                style={{ minHeight: 38, padding: "6px 12px" }}
                onClick={() => setSchemeId(sch.id)}
              >
                {sch.firstPct === 0 && sch.secondPct === 0 ? "0% (Normal)" : sch.label}
              </button>
            ))}
          </div>
        </div>

        {/* Collapsible Details for rare manual tweaks */}
        {showDetails && (
          <div
            className="grid-3"
            style={{
              paddingTop: 10,
              borderTop: "1px dashed var(--border)",
              gap: 8,
            }}
          >
            <div className="field-group">
              <label className="field-label">Warna</label>
              <input
                type="text"
                className="input"
                value={colorName}
                onChange={(e) => setColorName(e.target.value)}
                placeholder="WHITE / BLACK"
              />
            </div>
            <div className="field-group">
              <label className="field-label">Size</label>
              <select
                className="select"
                value={size}
                onChange={(e) => setSize(e.target.value)}
              >
                <option value="">- Kosong -</option>
                {GARMENT_SIZES.map((sz) => (
                  <option key={sz} value={sz}>
                    {sz}
                  </option>
                ))}
              </select>
            </div>
            <div className="field-group">
              <label className="field-label">Kategori Laporan</label>
              <select
                className="select"
                value={salesCategory}
                onChange={(e) => setSalesCategory(e.target.value as ProductCategory)}
              >
                {(["SP", "H1", "COUNTER", "NEW_PRODUCT"] as ProductCategory[]).map((c) => (
                  <option key={c} value={c}>
                    {productCategoryLabel(c)}
                  </option>
                ))}
              </select>
            </div>
            <div className="field-group" style={{ gridColumn: "1 / -1" }}>
              <label className="field-label">Catatan Item (Opsional)</label>
              <input
                type="text"
                className="input"
                value={itemNote}
                onChange={(e) => setItemNote(e.target.value)}
                placeholder="Event promo / keterangan singkat..."
              />
            </div>
          </div>
        )}

        {/* Live Subtotal & Netto + Fast Actions */}
        <div
          className="card-tint"
          style={{
            display: "flex",
            flexWrap: "wrap",
            alignItems: "center",
            justifyContent: "space-between",
            gap: 10,
            padding: "10px 12px",
          }}
        >
          <div style={{ minWidth: 160 }}>
            <div className="muted tabular" style={{ fontSize: 12 }}>
              Subtotal: {formatRupiah(subtotal)}
              {discountAmount > 0 ? ` · Diskon: -${formatRupiah(discountAmount)}` : ""}
            </div>
            <div
              className="tabular"
              style={{ fontSize: 20, fontWeight: 800, color: "var(--emerald)" }}
            >
              Netto: {formatRupiah(netto)}
              {qtyNum > 0 ? (
                <span className="faint" style={{ fontSize: 12, fontWeight: 600, marginLeft: 6 }}>
                  ({formatNumber(qtyNum)} pcs)
                </span>
              ) : null}
            </div>
          </div>

          <div className="row-gap" style={{ gap: 8, flexWrap: "wrap" }}>
            <button
              type="button"
              className="btn"
              style={{ minHeight: 44 }}
              disabled={saving}
              onClick={() => resetForNextScan(true)}
            >
              <RotateCcw size={15} />
              Scan Lanjut
            </button>
            <button
              type="button"
              className="btn btn-primary"
              style={{ minHeight: 44 }}
              disabled={saving || !rawSku.trim()}
              onClick={() => void handleSaveAndContinue()}
            >
              <Save size={15} />
              {saving ? "Menyimpan..." : "Simpan & Scan Lanjut"}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
