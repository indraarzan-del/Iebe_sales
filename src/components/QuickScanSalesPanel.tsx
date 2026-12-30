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
import { parseSkuCode, resolveSkuScan, type SkuMatchSource } from "../utils/skuParser";
import { resolveArticlePhoto } from "../utils/articlePhoto";
import { ArticlePhotoThumb } from "./ArticlePhotoThumb";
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
  rawBarcode: string;
  sku: string;
  articleCode: string;
  matchSource: SkuMatchSource;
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
  const [rawBarcode, setRawBarcode] = useState("");
  const [rawSku, setRawSku] = useState("");
  const [articleCode, setArticleCode] = useState("");
  const [matchSource, setMatchSource] = useState<SkuMatchSource>("NONE");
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

  const resolvedScan = useMemo(
    () => resolveSkuScan(rawBarcode || rawSku, articles),
    [rawBarcode, rawSku, articles]
  );
  const matchedArticle = resolvedScan.matchedArticle;
  const matchedPhotoSrc = useMemo(() => resolveArticlePhoto(matchedArticle), [matchedArticle]);
  const parsedSku = useMemo(() => parseSkuCode(rawBarcode || rawSku), [rawBarcode, rawSku]);
  const isUnmappedNumeric = Boolean(rawBarcode && resolvedScan.isUnmappedNumeric && !articleCode);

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
    rawBarcode,
    sku: rawSku,
    articleCode,
    matchSource,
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
    setRawBarcode("");
    setRawSku("");
    setArticleCode("");
    setMatchSource("NONE");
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
    const clean = incoming
      .replace(/[\u0000-\u001F\u007F\r\n\t]+/g, "")
      .trim()
      .toUpperCase()
      .replace(/\s+/g, "");
    if (!clean) return;

    setUndoSnapshot(captureSnapshot());

    // Scanning the exact same raw barcode again increments Qty quickly
    if (rawBarcode && rawBarcode === clean) {
      const nextQty = Math.min(10_000_000, Math.max(1, qtyNum) + 1);
      setQtyText(String(nextQty));
      setLastScanLabel(`Raw: ${clean} → SKU: ${articleCode || "Belum terdaftar"} (+1 → ${nextQty} pcs)`);
      return;
    }

    const resolved = resolveSkuScan(clean, articles);
    const matched = resolved.matchedArticle;

    // Never overwrite articleCode with raw digits-only barcode unless exact barcode matched Master SKU
    const nextArticleCode = resolved.resolvedArticleCode;
    const nextCatCode = resolved.resolvedCategoryCode;
    const nextCatName = resolved.resolvedCategoryName;
    const nextColor = resolved.resolvedColorName;
    const nextSize = resolved.resolvedSize;
    const nextPrice =
      matched && matched.hargaDefault > 0 ? String(matched.hargaDefault) : "";

    setRawBarcode(clean);
    setRawSku(resolved.isUnmappedNumeric ? "" : nextArticleCode || clean);
    setArticleCode(nextArticleCode);
    setMatchSource(resolved.matchSource);
    setCategoryCode(nextCatCode);
    setCategoryName(nextCatName);
    setColorName(nextColor);
    setSize(nextSize);
    setPriceText(nextPrice);
    setQtyText("1");
    setSchemeId(defaultScheme.id);

    if (resolved.isUnmappedNumeric) {
      setLastScanLabel(`Raw: ${clean} → SKU: Belum terpetakan (barcode angka)`);
      onNotify(
        `Barcode angka ${clean} belum terpetakan di Master SKU. Tidak di-auto-parse agar kode artikel tidak rusak.`,
        "error"
      );
      return;
    }

    const sourceTag =
      resolved.matchSource === "EXACT_BARCODE"
        ? "Barcode"
        : matched
        ? "Master"
        : "Parser";
    setLastScanLabel(
      `Raw: ${clean} → SKU: ${nextArticleCode}${nextSize ? ` · ${nextSize}` : ""} (${sourceTag})`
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
    setRawBarcode(undoSnapshot.rawBarcode);
    setRawSku(undoSnapshot.sku);
    setArticleCode(undoSnapshot.articleCode);
    setMatchSource(undoSnapshot.matchSource);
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
    if (!rawBarcode.trim() && !rawSku.trim()) {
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

    const safeArticleCode = (
      articleCode || (!parsedSku.isNumericOnly ? parsedSku.articleCode : "")
    ).trim();

    const draft: DailySaleItemDraft = {
      id: `${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
      category: salesCategory,
      bucket: productCategoryDefaultBucket(salesCategory),
      scheme: activeScheme,
      qtyText: String(qtyNum),
      priceText: String(priceNum),
      sku: (safeArticleCode || (!parsedSku.isNumericOnly ? rawSku : "")).trim().toUpperCase(),
      rawBarcode: rawBarcode.trim().toUpperCase(),
      articleCode: safeArticleCode,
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
    articleCode || (!parsedSku.isNumericOnly ? parsedSku.articleCode : "") || "Belum terpetakan",
    categoryName || (categoryCode ? categoryCode : ""),
    colorName,
    size,
    priceNum > 0 ? formatRupiah(priceNum) : "",
  ].filter(Boolean);

  const matchBadgeLabel =
    matchSource === "EXACT_BARCODE"
      ? "Barcode"
      : matchedArticle
      ? "Master"
      : isUnmappedNumeric
      ? "Angka"
      : "Parser";

  return (
    <div className="quick-scan-panel" style={{ display: "flex", flexDirection: "column", gap: 12 }}>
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
        className="card-tint quick-scan-readout"
        style={{
          padding: "8px 12px",
          display: "flex",
          alignItems: "center",
          justifyContent: "space-between",
          gap: 8,
          minHeight: 42,
        }}
      >
        {rawBarcode || rawSku ? (
          <div
            style={{
              display: "flex",
              alignItems: "center",
              gap: 8,
              minWidth: 0,
              flex: 1,
              overflow: "hidden",
            }}
          >
            {matchedPhotoSrc && (
              <ArticlePhotoThumb
                src={matchedPhotoSrc}
                alt={articleCode || rawSku || "Produk"}
                size={36}
              />
            )}
            <div
              style={{
                display: "flex",
                flexDirection: "column",
                gap: 3,
                minWidth: 0,
                flex: 1,
                overflow: "hidden",
              }}
            >
            <div
              style={{
                display: "flex",
                alignItems: "center",
                gap: 6,
                minWidth: 0,
                overflow: "hidden",
              }}
            >
              <span
                className={`badge ${
                  isUnmappedNumeric
                    ? "badge-amber"
                    : matchedArticle
                    ? "badge-emerald"
                    : "badge-indigo"
                }`}
                style={{ flexShrink: 0, padding: "2px 7px", fontSize: 10.5 }}
              >
                <Sparkles size={10} />
                {matchBadgeLabel}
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
            <div
              className="faint"
              style={{
                fontSize: 11,
                fontFamily: "monospace",
                whiteSpace: "nowrap",
                overflow: "hidden",
                textOverflow: "ellipsis",
              }}
              title={`Raw: ${rawBarcode || rawSku} -> SKU: ${articleCode || "Belum terpetakan"}`}
            >
              Raw: {rawBarcode || rawSku} {"->"} SKU: {articleCode || "Belum terpetakan"}
            </div>
            </div>
          </div>
        ) : (
          <span className="muted" style={{ fontSize: 12.5 }}>
            Belum ada barcode — arahkan scanner / kamera untuk auto-isi.
          </span>
        )}

        {(rawBarcode || rawSku) && (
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
      <div className="sku-item-card quick-scan-form-card" style={{ gap: 12 }}>
        <div className="grid-2 quick-scan-grid" style={{ gap: 10 }}>
          <div className="field-group">
            <label className="field-label" htmlFor="quick-scan-qty">
              Qty (pcs)
            </label>
            <div style={{ display: "flex", gap: 6, alignItems: "center" }}>
              <button
                type="button"
                className="btn quick-scan-qty-btn"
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
                className="input tabular quick-scan-qty-input"
                value={qtyText}
                onChange={(e) => setQtyText(e.target.value)}
              />
              <button
                type="button"
                className="btn quick-scan-qty-btn"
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
              className="input tabular quick-scan-price-input"
              style={{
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
          <div className="chip-row quick-scan-chip-row">
            {availableSchemes.map((sch) => (
              <button
                key={sch.id}
                type="button"
                className={`chip-btn quick-scan-chip-btn ${activeScheme.id === sch.id ? "active" : ""}`}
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
          className="card-tint quick-scan-summary-bar"
          style={{
            display: "flex",
            flexWrap: "wrap",
            alignItems: "center",
            justifyContent: "space-between",
            gap: 10,
            padding: "10px 12px",
          }}
        >
          <div style={{ minWidth: 0, flex: "1 1 160px" }}>
            <div className="muted tabular quick-scan-subtotal">
              Subtotal: {formatRupiah(subtotal)}
              {discountAmount > 0 ? ` · Diskon: -${formatRupiah(discountAmount)}` : ""}
            </div>
            <div className="tabular quick-scan-netto">
              Netto: {formatRupiah(netto)}
              {qtyNum > 0 ? (
                <span className="faint" style={{ fontSize: 11.5, fontWeight: 600, marginLeft: 6 }}>
                  ({formatNumber(qtyNum)} pcs)
                </span>
              ) : null}
            </div>
          </div>

          <div className="row-gap quick-scan-actions" style={{ gap: 8, flexWrap: "wrap" }}>
            <button
              type="button"
              className="btn quick-scan-action-btn"
              disabled={saving}
              onClick={() => resetForNextScan(true)}
            >
              <RotateCcw size={14} />
              Scan Lanjut
            </button>
            <button
              type="button"
              className="btn btn-primary quick-scan-action-btn"
              disabled={saving || (!rawBarcode.trim() && !rawSku.trim())}
              onClick={() => void handleSaveAndContinue()}
            >
              <Save size={14} />
              {saving ? "Menyimpan..." : "Simpan & Scan Lanjut"}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
