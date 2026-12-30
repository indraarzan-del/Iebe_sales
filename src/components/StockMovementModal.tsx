import { CheckSquare, Copy, Database, Plus, Printer, Sparkles, Square, Trash2, X } from "lucide-react";
import { useMemo, useState } from "react";
import { BarcodeScannerBar } from "./BarcodeScannerBar";
import { ArticlePhotoThumb } from "./ArticlePhotoThumb";
import type {
  ArticleMaster,
  MovementType,
  ProductCategory,
  StockBucket,
  StockMovement,
  StockMovementItemDraft,
  StoreOutlet,
  WorkspaceRole,
} from "../types/models";
import {
  GARMENT_SIZES,
  movementLabel,
  normalizeGarmentSize,
  parseProductCategory,
  productCategoryDefaultBucket,
  productCategoryLabel,
  resolveMovementBucket,
} from "../types/models";
import { saveArticle } from "../services/articleRepository";
import {
  saveStockMovementsBatch,
  saveStockMovementsToMultipleStores,
  saveStoreAddressOnly,
  updateStockMovement,
} from "../services/kasirRepository";
import { resolveStoreAddressDisplay } from "../services/storeAddressService";
import {
  buildSuratJalanPrintHtml,
  buildSuratJalanShareText,
  printHtmlDocument,
} from "../utils/exports";
import {
  formatDateDisplay,
  formatNumber,
  formatRupiah,
  formatSjWithNote,
  generateNextSjNumber,
  generateSequentialSjNumbers,
  parseLongInput,
  resolveReferenceNo,
  stripManualRefPrefix,
  todayDateKey,
} from "../utils/formatters";
import {
  SKU_CATEGORY_MAP,
  SKU_COLOR_MAP,
  aggregateSuratJalanRows,
  computeSuratJalanDiscount,
  findArticleForSku,
  parseSkuCode,
  terbilangRupiah,
} from "../utils/skuParser";

export type StockModalConfig =
  | {
      kind: "GUDANG_KIRIM";
      originStore: StoreOutlet;
    }
  | {
      kind: "GUDANG_SUPPLIER";
      originStore: StoreOutlet;
    }
  | {
      kind: "GUDANG_TERIMA_RETUR";
      originStore: StoreOutlet;
    }
  | {
      kind: "STORE_MOVEMENT";
      store: StoreOutlet;
      initialTab?: "TERIMA" | "MUTASI" | "RETUR";
    }
  | {
      kind: "EDIT_MOVEMENT";
      movement: StockMovement;
    };

interface StockMovementModalProps {
  ownerUid: string;
  role: WorkspaceRole;
  isSpgMode?: boolean;
  stores: StoreOutlet[];
  existingMovements: StockMovement[];
  articles?: ArticleMaster[];
  config: StockModalConfig;
  onClose: () => void;
  onSaved: (message: string) => void;
  onNotify?: (message: string, kind?: "success" | "error") => void;
}

function makeItemDraft(includeCategoryMetadata: boolean, seed?: Partial<StockMovementItemDraft>): StockMovementItemDraft {
  return {
    id: `${Date.now()}_${Math.random().toString(36).slice(2, 8)}`,
    category: seed?.category ?? "COUNTER",
    bucket: seed?.bucket ?? "REGULAR",
    sku: seed?.sku ?? "",
    size: seed?.size ?? "L",
    includeCategoryMetadata,
    qtyText: seed?.qtyText ?? "",
    priceText: seed?.priceText ?? "",
    articleCode: seed?.articleCode,
    namaBarang: seed?.namaBarang,
    categoryCode: seed?.categoryCode,
    categoryName: seed?.categoryName,
    colorCode: seed?.colorCode,
    colorName: seed?.colorName,
    itemNote: seed?.itemNote,
  };
}

export function StockMovementModal({
  ownerUid,
  role,
  isSpgMode,
  stores,
  existingMovements,
  articles = [],
  config,
  onClose,
  onSaved,
  onNotify,
}: StockMovementModalProps) {
  const spgMode = Boolean(isSpgMode ?? role === "SPG");
  const isEdit = config.kind === "EDIT_MOVEMENT";
  const isGudangFlow =
    config.kind === "GUDANG_KIRIM" ||
    config.kind === "GUDANG_SUPPLIER" ||
    config.kind === "GUDANG_TERIMA_RETUR";
  const hideCategory = isGudangFlow;

  const activeStores = useMemo(
    () =>
      stores
        .filter((s) => s.active && s.id !== "HO" && s.id !== "GUDANG_HO")
        .sort((a, b) => a.channel.localeCompare(b.channel) || a.name.toLowerCase().localeCompare(b.name.toLowerCase())),
    [stores]
  );

  // Store-mode tabs: Terima Gudang, Mutasi Antar Toko, Retur ke Gudang (HO)
  const [storeTab, setStoreTab] = useState<"TERIMA" | "MUTASI" | "RETUR">(
    config.kind === "STORE_MOVEMENT" ? config.initialTab ?? "TERIMA" : "TERIMA"
  );
  const [mutasiDirection, setMutasiDirection] = useState<"TRANSFER_OUT" | "TRANSFER_IN">("TRANSFER_OUT");

  const resolvedType: MovementType = useMemo(() => {
    if (config.kind === "EDIT_MOVEMENT") return config.movement.type;
    if (config.kind === "GUDANG_KIRIM") return "TRANSFER_OUT";
    if (config.kind === "GUDANG_SUPPLIER") return "IN_REGULAR";
    if (config.kind === "GUDANG_TERIMA_RETUR") return "OUT_RETURN";
    if (storeTab === "TERIMA") return "IN_REGULAR";
    if (storeTab === "MUTASI") return mutasiDirection;
    return "OUT_RETURN";
  }, [config, storeTab, mutasiDirection]);

  const [dateKey, setDateKey] = useState(
    config.kind === "EDIT_MOVEMENT" ? config.movement.dateKey : todayDateKey()
  );

  const defaultSj = useMemo(() => {
    if (config.kind === "EDIT_MOVEMENT") return resolveReferenceNo(config.movement);
    return generateNextSjNumber(
      resolvedType,
      dateKey,
      existingMovements,
      config.kind === "GUDANG_KIRIM",
      config.kind === "GUDANG_SUPPLIER"
    );
  }, [config, resolvedType, dateKey, existingMovements]);

  const [sjNumber, setSjNumber] = useState(defaultSj);
  const [note, setNote] = useState(
    config.kind === "EDIT_MOVEMENT" ? stripManualRefPrefix(config.movement.note) : ""
  );
  const [returnReason, setReturnReason] = useState("");
  const [supplierName, setSupplierName] = useState("Supplier Pusat");

  // Single counterpart selection (Mutasi Antar Toko or Gudang Terima Retur)
  const defaultCounterpartId = useMemo(() => {
    if (config.kind === "STORE_MOVEMENT") {
      return activeStores.find((s) => s.id !== config.store.id)?.id ?? "";
    }
    return activeStores[0]?.id ?? "";
  }, [activeStores, config]);
  const [counterpartId, setCounterpartId] = useState(defaultCounterpartId);

  // Multi-store selection for GUDANG_KIRIM
  const [selectedStoreIds, setSelectedStoreIds] = useState<string[]>([]);
  const [storeSearch, setStoreSearch] = useState("");

  // Multi-item SKU + Size rows
  const [items, setItems] = useState<StockMovementItemDraft[]>(() => {
    if (config.kind === "EDIT_MOVEMENT") {
      const m = config.movement;
      return [
        makeItemDraft(false, {
          category: parseProductCategory(m.productCategory),
          bucket: resolveMovementBucket(m),
          sku: m.sku,
          size: normalizeGarmentSize(m.size) || "L",
          qtyText: String(m.qty),
          priceText: m.unitPrice > 0 ? String(m.unitPrice) : "",
        }),
      ];
    }
    return [makeItemDraft(!hideCategory)];
  });

  const [previewOpen, setPreviewOpen] = useState(false);
  const [showSjPhotos, setShowSjPhotos] = useState(false);
  const [saving, setSaving] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [quickSavingId, setQuickSavingId] = useState<string | null>(null);

  // PT. IWAK BANDENG (IE-BE) Surat Jalan print metadata
  const [sjCity, setSjCity] = useState("Bekasi");
  const [sjDestAddress, setSjDestAddress] = useState("");
  const [sjExpedition, setSjExpedition] = useState("");
  const [sjDiscount, setSjDiscount] = useState("");
  const [sjMaker, setSjMaker] = useState("SYAEFUL");
  const [sjApprover, setSjApprover] = useState("JAJAT");
  const [sjSpg, setSjSpg] = useState("");
  const [quickAddrOpen, setQuickAddrOpen] = useState(false);
  const [quickAddrText, setQuickAddrText] = useState("");
  const [quickAddrCity, setQuickAddrCity] = useState("");
  const [quickAddrExp, setQuickAddrExp] = useState("");
  const [quickAddrSaving, setQuickAddrSaving] = useState(false);
  const [scanUndoStack, setScanUndoStack] = useState<Array<{ prevItems: StockMovementItemDraft[]; label: string }>>([]);
  const [lastScanLabel, setLastScanLabel] = useState("");

  const filteredStoresForKirim = useMemo(() => {
    const q = storeSearch.trim().toLowerCase();
    return activeStores.filter(
      (s) => !q || s.name.toLowerCase().includes(q) || s.id.toLowerCase().includes(q)
    );
  }, [activeStores, storeSearch]);

  const selectedStoresList = useMemo(
    () => activeStores.filter((s) => selectedStoreIds.includes(s.id)),
    [activeStores, selectedStoreIds]
  );

  // Sequential SJ numbers for multi-store Kirim Barang
  const multiStoreSjNumbers = useMemo(() => {
    if (config.kind !== "GUDANG_KIRIM") return [];
    return generateSequentialSjNumbers(
      "TRANSFER_OUT",
      dateKey,
      existingMovements,
      Math.max(1, selectedStoresList.length),
      true,
      false
    );
  }, [config.kind, dateKey, existingMovements, selectedStoresList.length]);

  const totalQty = useMemo(
    () => items.reduce((sum, item) => sum + parseLongInput(item.qtyText, 10_000_000), 0),
    [items]
  );
  const totalValue = useMemo(
    () =>
      items.reduce(
        (sum, item) =>
          sum +
          parseLongInput(item.qtyText, 10_000_000) *
            parseLongInput(item.priceText, 100_000_000_000),
        0
      ),
    [items]
  );

  const switchStoreTab = (tab: "TERIMA" | "MUTASI" | "RETUR") => {
    setStoreTab(tab);
    const nextType: MovementType =
      tab === "TERIMA" ? "IN_REGULAR" : tab === "MUTASI" ? mutasiDirection : "OUT_RETURN";
    setSjNumber(generateNextSjNumber(nextType, dateKey, existingMovements, false, false));
  };

  const toggleStoreCheck = (id: string) => {
    setSelectedStoreIds((prev) =>
      prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]
    );
  };

  const addItemRow = () => {
    setItems((prev) => [...prev, makeItemDraft(!hideCategory)]);
  };

  const updateItemRow = (id: string, patch: Partial<StockMovementItemDraft>) => {
    setItems((prev) => prev.map((r) => (r.id === id ? { ...r, ...patch } : r)));
  };

  const handleSkuInputChange = (id: string, rawSku: string) => {
    const parsed = parseSkuCode(rawSku);
    const matched = findArticleForSku(rawSku, articles);
    setItems((prev) =>
      prev.map((row) => {
        if (row.id !== id) return row;
        const nextPrice =
          matched && matched.hargaDefault > 0 && (!row.priceText.trim() || row.articleCode !== parsed.articleCode)
            ? String(matched.hargaDefault)
            : row.priceText;
        return {
          ...row,
          sku: rawSku,
          size: parsed.size || row.size,
          articleCode: matched?.articleCode || parsed.articleCode || undefined,
          namaBarang: matched?.namaBarang || parsed.categoryName || undefined,
          categoryCode: matched?.categoryCode || parsed.categoryCode || undefined,
          categoryName: matched?.categoryName || parsed.categoryName || undefined,
          colorCode: matched?.colorCode || parsed.colorCode || undefined,
          colorName: matched?.colorName || parsed.colorName || undefined,
          priceText: nextPrice,
        };
      })
    );
  };

  const handleQuickSaveArticle = async (item: StockMovementItemDraft) => {
    const parsed = parseSkuCode(item.sku);
    const articleCode = (parsed.articleCode || item.sku.trim().toUpperCase()).replace(/\s+/g, "");
    if (!articleCode) {
      setErrorMsg("Masukkan kode SKU / artikel terlebih dahulu.");
      return;
    }
    setQuickSavingId(item.id);
    setErrorMsg(null);
    try {
      const priceNum = parseLongInput(item.priceText, 100_000_000_000);
      const res = await saveArticle(ownerUid, role === "OWNER", {
        articleCode,
        namaBarang: item.namaBarang || parsed.categoryName || articleCode,
        categoryCode: item.categoryCode || parsed.categoryCode,
        categoryName: item.categoryName || parsed.categoryName,
        colorCode: item.colorCode || parsed.colorCode,
        colorName: item.colorName || parsed.colorName,
        hargaDefault: priceNum,
        sizes: [normalizeGarmentSize(item.size) || "L"],
        source: "MANUAL",
      });
      const noteMsg =
        res.mode === "LOCAL_FALLBACK"
          ? `Artikel ${res.article.articleCode} tersimpan lokal (cache).`
          : `Artikel ${res.article.articleCode} ditambahkan ke Master SKU.`;
      if (onNotify) onNotify(noteMsg, "success");
      else onSaved(noteMsg);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : "Gagal menyimpan artikel ke Master SKU.");
    } finally {
      setQuickSavingId(null);
    }
  };

  const canQuickSaveArticle = role === "OWNER" || role === "SPV" || role === "GUDANG";

  const handleBarcodeScan = (rawCode: string) => {
    const clean = rawCode.trim().toUpperCase().replace(/\s+/g, "");
    if (!clean) return;
    const parsed = parseSkuCode(clean);
    const matched = findArticleForSku(clean, articles);
    const targetSize = parsed.size || "L";
    const resolvedPrice = matched && matched.hargaDefault > 0 ? String(matched.hargaDefault) : "";
    const catBadge = matched?.categoryName || parsed.categoryName || "";

    setScanUndoStack((prev) => [{ prevItems: items, label: clean }, ...prev.slice(0, 19)]);
    setLastScanLabel(`${clean}${catBadge ? ` · ${catBadge}` : ""}${parsed.colorName ? ` · ${parsed.colorName}` : ""} · ${targetSize}`);

    setItems((prev) => {
      // Increment qty if matching raw SKU + size already exists
      const matchIdx = prev.findIndex(
        (r) =>
          r.sku.trim().toUpperCase() === clean &&
          normalizeGarmentSize(r.size) === targetSize
      );
      if (matchIdx >= 0) {
        return prev.map((r, i) =>
          i === matchIdx
            ? { ...r, qtyText: String(parseLongInput(r.qtyText, 10_000_000) + 1) }
            : r
        );
      }
      // Reuse single empty initial row if present
      if (prev.length === 1 && !prev[0].sku.trim() && !prev[0].qtyText.trim()) {
        return [
          {
            ...prev[0],
            sku: clean,
            size: targetSize,
            qtyText: "1",
            priceText: resolvedPrice || prev[0].priceText,
            articleCode: matched?.articleCode || parsed.articleCode || undefined,
            namaBarang: matched?.namaBarang || parsed.categoryName || undefined,
            categoryCode: matched?.categoryCode || parsed.categoryCode || undefined,
            categoryName: matched?.categoryName || parsed.categoryName || undefined,
            colorCode: matched?.colorCode || parsed.colorCode || undefined,
            colorName: matched?.colorName || parsed.colorName || undefined,
          },
        ];
      }
      return [
        ...prev,
        makeItemDraft(!hideCategory, {
          sku: clean,
          size: targetSize,
          qtyText: "1",
          priceText: resolvedPrice,
          articleCode: matched?.articleCode || parsed.articleCode || undefined,
          namaBarang: matched?.namaBarang || parsed.categoryName || undefined,
          categoryCode: matched?.categoryCode || parsed.categoryCode || undefined,
          categoryName: matched?.categoryName || parsed.categoryName || undefined,
          colorCode: matched?.colorCode || parsed.colorCode || undefined,
          colorName: matched?.colorName || parsed.colorName || undefined,
        }),
      ];
    });
  };

  const handleUndoScan = () => {
    setScanUndoStack((prev) => {
      if (prev.length === 0) return prev;
      const [latest, ...rest] = prev;
      setItems(latest.prevItems);
      setLastScanLabel("");
      return rest;
    });
  };

  const removeItemRow = (id: string) => {
    setItems((prev) => (prev.length <= 1 ? prev : prev.filter((r) => r.id !== id)));
  };

  const validItems = useMemo(
    () => items.filter((i) => parseLongInput(i.qtyText, 10_000_000) > 0),
    [items]
  );

  const modalTitle = useMemo(() => {
    switch (config.kind) {
      case "GUDANG_KIRIM":
        return "Kirim Barang ke Toko (Multi-SKU & Multi-Cabang)";
      case "GUDANG_SUPPLIER":
        return "Terima Barang dari Supplier";
      case "GUDANG_TERIMA_RETUR":
        return "Terima Retur dari Toko ke Gudang HO";
      case "STORE_MOVEMENT":
        return `Pergerakan Stok · ${config.store.name}`;
      case "EDIT_MOVEMENT":
        return `Edit ${movementLabel(config.movement.type)}`;
    }
  }, [config]);

  const sjPreviewMeta = useMemo(() => {
    const activeSj =
      config.kind === "GUDANG_KIRIM" && multiStoreSjNumbers.length > 0
        ? multiStoreSjNumbers.join(", ")
        : sjNumber;
    const sourceLabel =
      config.kind === "GUDANG_SUPPLIER"
        ? supplierName.trim() || "Supplier"
        : config.kind === "GUDANG_KIRIM"
        ? config.originStore.name
        : config.kind === "GUDANG_TERIMA_RETUR"
        ? activeStores.find((s) => s.id === counterpartId)?.name || "Toko"
        : config.kind === "STORE_MOVEMENT"
        ? storeTab === "TERIMA"
          ? "Gudang HO"
          : config.store.name
        : config.movement.storeName;

    const destLabel =
      config.kind === "GUDANG_KIRIM"
        ? selectedStoresList.map((s) => s.name).join(", ") || "(Belum pilih toko)"
        : config.kind === "GUDANG_SUPPLIER"
        ? config.originStore.name
        : config.kind === "GUDANG_TERIMA_RETUR"
        ? config.originStore.name
        : config.kind === "STORE_MOVEMENT"
        ? storeTab === "RETUR"
          ? "Gudang HO"
          : storeTab === "MUTASI"
          ? activeStores.find((s) => s.id === counterpartId)?.name || "-"
          : config.store.name
        : config.movement.counterpartStoreName || "Gudang HO";

    const fullNote =
      storeTab === "RETUR" && returnReason.trim()
        ? `${returnReason.trim()}${note.trim() ? ` · ${note.trim()}` : ""}`
        : note.trim();

    const targetStoreObj =
      config.kind === "GUDANG_KIRIM"
        ? selectedStoresList[0]
        : config.kind === "GUDANG_TERIMA_RETUR"
        ? activeStores.find((s) => s.id === counterpartId)
        : config.kind === "STORE_MOVEMENT"
        ? storeTab === "MUTASI"
          ? activeStores.find((s) => s.id === counterpartId)
          : config.store
        : undefined;

    const resolvedAddr = resolveStoreAddressDisplay(destLabel, targetStoreObj);
    const autoDestAddress = resolvedAddr.addressLine;
    const autoExpedition = resolvedAddr.expedition;
    const autoSpgName = targetStoreObj?.spgName ? targetStoreObj.spgName : "";

    return {
      activeSj,
      sourceLabel,
      destLabel,
      fullNote,
      autoDestAddress,
      autoExpedition,
      autoSpgName,
      targetStoreObj,
      hasMasterAddress: resolvedAddr.hasAddress,
    };
  }, [
    config,
    multiStoreSjNumbers,
    sjNumber,
    supplierName,
    activeStores,
    counterpartId,
    storeTab,
    selectedStoresList,
    returnReason,
    note,
  ]);

  const previewItemsList = validItems.length > 0 ? validItems : items;
  const previewMatrixRows = useMemo(
    () => aggregateSuratJalanRows(previewItemsList, articles),
    [previewItemsList, articles]
  );
  const previewGrossTotal = useMemo(
    () => previewMatrixRows.reduce((sum, r) => sum + r.subtotal, 0),
    [previewMatrixRows]
  );
  const previewDiscountInfo = useMemo(
    () => computeSuratJalanDiscount(sjDiscount, previewGrossTotal),
    [sjDiscount, previewGrossTotal]
  );

  const handleSaveQuickAddress = async () => {
    const store = sjPreviewMeta.targetStoreObj;
    if (!store) return;
    if (!quickAddrText.trim() && !quickAddrCity.trim()) {
      setErrorMsg("Isi minimal alamat atau kota toko.");
      return;
    }
    setQuickAddrSaving(true);
    setErrorMsg(null);
    try {
      const res = await saveStoreAddressOnly(ownerUid, {
        store,
        address: quickAddrText,
        city: quickAddrCity,
        expeditionDefault: quickAddrExp,
      });
      setSjDestAddress([quickAddrText.trim(), quickAddrCity.trim()].filter(Boolean).join(", "));
      if (quickAddrExp.trim()) setSjExpedition(quickAddrExp.trim());
      setQuickAddrOpen(false);
      const msg = res.syncedToCloud
        ? `Alamat ${store.name} tersimpan ke Master Toko.`
        : `Alamat ${store.name} tersimpan di cache lokal.`;
      if (onNotify) onNotify(msg, "success");
      else onSaved(msg);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : "Gagal menyimpan alamat toko.");
    } finally {
      setQuickAddrSaving(false);
    }
  };

  const handlePrintSj = () => {
    const effectiveExp = sjExpedition.trim() || sjPreviewMeta.autoExpedition;
    const expNote = effectiveExp ? `Ekspedisi: ${effectiveExp}` : "";
    const combinedNote = [sjPreviewMeta.fullNote, expNote].filter(Boolean).join(" · ");
    const html = buildSuratJalanPrintHtml({
      title: modalTitle,
      sjNumber: sjPreviewMeta.activeSj,
      dateKey,
      sourceLabel: sjPreviewMeta.sourceLabel,
      destLabel: sjPreviewMeta.destLabel,
      destAddress: sjDestAddress.trim() || sjPreviewMeta.autoDestAddress,
      city: sjCity.trim() || "Bekasi",
      discountText: sjDiscount.trim(),
      makerName: sjMaker.trim() || "SYAEFUL",
      approverName: sjApprover.trim() || "JAJAT",
      spgName: sjSpg.trim() || sjPreviewMeta.autoSpgName,
      extraHeaderLine: effectiveExp ? `Expedisi: ${effectiveExp}` : "",
      items: previewItemsList,
      articles,
      note: combinedNote,
      hideCategory,
      showPhotos: showSjPhotos,
    });
    printHtmlDocument(html);
  };

  const handleCopyShareText = async () => {
    const text = buildSuratJalanShareText({
      title: modalTitle,
      sjNumber: sjPreviewMeta.activeSj,
      dateKey,
      sourceLabel: sjPreviewMeta.sourceLabel,
      destLabel: sjPreviewMeta.destLabel,
      items: validItems.length > 0 ? validItems : items,
      note: sjPreviewMeta.fullNote,
      hideCategory,
    });
    try {
      await navigator.clipboard.writeText(text);
      onSaved("Teks Surat Jalan disalin ke clipboard (siap kirim WhatsApp).");
    } catch {
      setErrorMsg("Gagal menyalin otomatis. Gunakan tombol Cetak SJ.");
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    if (validItems.length === 0) {
      setErrorMsg("Minimal 1 baris barang dengan Qty >= 1 harus diisi.");
      return;
    }

    setSaving(true);
    try {
      if (config.kind === "EDIT_MOVEMENT") {
        const first = validItems[0];
        const cleanNote = formatSjWithNote(sjNumber, note);
        await updateStockMovement(ownerUid, config.movement.id, {
          dateKey,
          qty: parseLongInput(first.qtyText, 10_000_000),
          unitPrice: parseLongInput(first.priceText, 100_000_000_000),
          note: cleanNote,
          sku: first.sku,
          size: first.size,
          stockBucket: first.bucket,
          productCategory: first.category,
        });
        onSaved("Perubahan data mutasi / retur berhasil disimpan.");
        onClose();
        return;
      }

      if (config.kind === "GUDANG_KIRIM") {
        if (selectedStoresList.length === 0) {
          setErrorMsg("Pilih minimal 1 toko tujuan pengiriman.");
          setSaving(false);
          return;
        }
        const count = await saveStockMovementsToMultipleStores(ownerUid, {
          originStore: config.originStore,
          destinationStores: selectedStoresList,
          dateKey,
          items: validItems,
          sjNumbersPerStore: multiStoreSjNumbers,
          autoPairTransfer: true,
          extraNote: note,
          createPendingForDestination: true,
          omitCategoryMetadata: true,
        });
        onSaved(`Pengiriman multi-SKU ke ${count} toko berhasil dicatat serentak.`);
        onClose();
        return;
      }

      if (config.kind === "GUDANG_SUPPLIER") {
        const supStore: StoreOutlet = {
          id: "SUPPLIER",
          userId: ownerUid,
          channel: "RAMAYANA",
          name: supplierName.trim() || "Supplier",
          spgName: "",
          city: "",
          contactEmail: "",
          contactPhone: "",
          initialStock: 0,
          initialStockRegular: 0,
          initialStockNew: 0,
          targetRevenue: 0,
          targetQty: 0,
          active: true,
        };
        await saveStockMovementsBatch(ownerUid, {
          store: config.originStore,
          type: "IN_REGULAR",
          dateKey,
          items: validItems,
          counterpartStore: supStore,
          autoPairTransfer: false,
          note: formatSjWithNote(sjNumber, note),
          createPendingForDestination: false,
          omitCategoryMetadata: true,
        });
        onSaved("Penerimaan barang dari supplier berhasil disimpan ke Gudang HO.");
        onClose();
        return;
      }

      if (config.kind === "GUDANG_TERIMA_RETUR") {
        const srcStore = activeStores.find((s) => s.id === counterpartId);
        if (!srcStore) {
          setErrorMsg("Pilih toko pengirim retur.");
          setSaving(false);
          return;
        }
        await saveStockMovementsBatch(ownerUid, {
          store: srcStore,
          type: "OUT_RETURN",
          dateKey,
          items: validItems,
          counterpartStore: config.originStore,
          autoPairTransfer: false,
          note: formatSjWithNote(sjNumber, note),
          createPendingForDestination: false,
          omitCategoryMetadata: true,
        });
        onSaved(`Retur dari ${srcStore.name} berhasil dicatat.`);
        onClose();
        return;
      }

      // STORE_MOVEMENT mode: Terima Gudang, Mutasi Antar Toko, or Retur ke Gudang (HO)
      if (config.kind === "STORE_MOVEMENT") {
        if (storeTab === "TERIMA") {
          const hoCounterpart: StoreOutlet = {
            id: "HO",
            userId: ownerUid,
            channel: config.store.channel,
            name: "Gudang HO",
            spgName: "",
            city: "",
            contactEmail: "",
            contactPhone: "",
            initialStock: 0,
            initialStockRegular: 0,
            initialStockNew: 0,
            targetRevenue: 0,
            targetQty: 0,
            active: true,
          };
          await saveStockMovementsBatch(ownerUid, {
            store: config.store,
            type: "IN_REGULAR",
            dateKey,
            items: validItems,
            counterpartStore: hoCounterpart,
            autoPairTransfer: false,
            note: formatSjWithNote(sjNumber, note),
            createPendingForDestination: role === "SPG",
            omitCategoryMetadata: false,
          });
          onSaved("Penerimaan gudang untuk toko berhasil dicatat.");
        } else if (storeTab === "MUTASI") {
          const target = activeStores.find((s) => s.id === counterpartId);
          if (!target) {
            setErrorMsg("Pilih toko lawan untuk mutasi antar toko.");
            setSaving(false);
            return;
          }
          await saveStockMovementsBatch(ownerUid, {
            store: config.store,
            type: mutasiDirection,
            dateKey,
            items: validItems,
            counterpartStore: target,
            autoPairTransfer: true,
            note: formatSjWithNote(sjNumber, note),
            createPendingForDestination: true,
            omitCategoryMetadata: false,
          });
          onSaved(`Mutasi antar toko (${config.store.name} ↔ ${target.name}) berhasil dicatat.`);
        } else {
          // Retur ke Gudang (HO) -> automatically destined to Gudang HO, type OUT_RETURN, SJ-RT
          const hoCounterpart: StoreOutlet = {
            id: "HO",
            userId: ownerUid,
            channel: config.store.channel,
            name: "Gudang HO (Pusat Distribusi)",
            spgName: "",
            city: "",
            contactEmail: "",
            contactPhone: "",
            initialStock: 0,
            initialStockRegular: 0,
            initialStockNew: 0,
            targetRevenue: 0,
            targetQty: 0,
            active: true,
          };
          const combinedNote = returnReason.trim()
            ? `${returnReason.trim()}${note.trim() ? ` · ${note.trim()}` : ""}`
            : note.trim();
          await saveStockMovementsBatch(ownerUid, {
            store: config.store,
            type: "OUT_RETURN",
            dateKey,
            items: validItems,
            counterpartStore: hoCounterpart,
            autoPairTransfer: false,
            note: formatSjWithNote(sjNumber, combinedNote),
            createPendingForDestination: true,
            omitCategoryMetadata: false,
          });
          onSaved(
            role === "SPG"
              ? "Pengajuan Retur ke Gudang (HO) terkirim — menunggu persetujuan Owner / SPV."
              : "Retur ke Gudang (HO) berhasil dicatat."
          );
        }
        onClose();
      }
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : "Gagal menyimpan pergerakan stok.");
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="modal-backdrop">
      <div className="modal-card wide">
        <div className="modal-header">
          <div>
            <strong style={{ fontSize: 16 }}>{modalTitle}</strong>
            <div className="muted" style={{ fontSize: 12 }}>
              {hideCategory
                ? "Fokus SKU / Artikel + Varian Size (S–5XL), Qty & Harga Satuan"
                : "Pencatatan Terima Gudang, Mutasi Antar Toko & Retur ke Gudang (HO)"}
            </div>
          </div>
          <button type="button" className="btn-icon" onClick={onClose} aria-label="Tutup">
            <X size={18} />
          </button>
        </div>

        <form onSubmit={handleSubmit} style={{ display: "flex", flexDirection: "column", minHeight: 0, flex: 1 }}>
          <div className="modal-body">
            {errorMsg && <div className="banner banner-red">{errorMsg}</div>}

            {/* 3 Separate Tabs for Store Mode */}
            {config.kind === "STORE_MOVEMENT" && (
              <div className="chip-row">
                <button
                  type="button"
                  className={`chip-btn ${storeTab === "TERIMA" ? "active" : ""}`}
                  onClick={() => switchStoreTab("TERIMA")}
                >
                  Terima Gudang
                </button>
                <button
                  type="button"
                  className={`chip-btn ${storeTab === "MUTASI" ? "active-indigo" : ""}`}
                  onClick={() => switchStoreTab("MUTASI")}
                >
                  Mutasi Antar Toko
                </button>
                <button
                  type="button"
                  className={`chip-btn ${storeTab === "RETUR" ? "active" : ""}`}
                  onClick={() => switchStoreTab("RETUR")}
                >
                  Retur ke Gudang (HO)
                </button>
              </div>
            )}

            {/* Top Form Controls */}
            <div className="grid-2">
              <div className="field-group">
                <label className="field-label">Tanggal Transaksi</label>
                <input
                  type="date"
                  className="input"
                  value={dateKey}
                  onChange={(e) => {
                    const nextDate = e.target.value;
                    setDateKey(nextDate);
                    if (!isEdit && config.kind !== "GUDANG_KIRIM") {
                      setSjNumber(
                        generateNextSjNumber(
                          resolvedType,
                          nextDate,
                          existingMovements,
                          false,
                          config.kind === "GUDANG_SUPPLIER"
                        )
                      );
                    }
                  }}
                />
              </div>

              {config.kind !== "GUDANG_KIRIM" ? (
                <div className="field-group">
                  <label className="field-label">Nomor Surat Jalan (SJ)</label>
                  <input
                    type="text"
                    className="input"
                    value={sjNumber}
                    onChange={(e) => setSjNumber(e.target.value)}
                    placeholder="Contoh: SJ-RT-2612-001"
                  />
                </div>
              ) : (
                <div className="field-group">
                  <label className="field-label">Penomoran Surat Jalan Otomatis</label>
                  <div className="input" style={{ display: "flex", alignItems: "center", background: "var(--bg-subtle)" }}>
                    {selectedStoresList.length === 0
                      ? multiStoreSjNumbers[0]
                      : `${multiStoreSjNumbers[0]} s/d ${multiStoreSjNumbers[multiStoreSjNumbers.length - 1]}`}
                  </div>
                </div>
              )}
            </div>

            {/* Destination / Counterpart Pickers */}
            {config.kind === "GUDANG_KIRIM" && (
              <div className="card-tint" style={{ display: "flex", flexDirection: "column", gap: 8 }}>
                <div className="row-between">
                  <strong style={{ fontSize: 13 }}>
                    Pilih Toko Tujuan ({selectedStoreIds.length} terpilih · Multi-Cabang Serentak)
                  </strong>
                  <div className="row-gap">
                    <button
                      type="button"
                      className="btn btn-sm"
                      onClick={() => setSelectedStoreIds(filteredStoresForKirim.map((s) => s.id))}
                    >
                      Pilih Semua ({filteredStoresForKirim.length})
                    </button>
                    <button
                      type="button"
                      className="btn btn-sm"
                      onClick={() => setSelectedStoreIds([])}
                    >
                      Kosongkan
                    </button>
                  </div>
                </div>
                <input
                  type="search"
                  className="input"
                  placeholder="Cari nama atau ID cabang..."
                  value={storeSearch}
                  onChange={(e) => setStoreSearch(e.target.value)}
                />
                <div className="store-checklist">
                  {filteredStoresForKirim.map((s) => {
                    const checked = selectedStoreIds.includes(s.id);
                    const sjIndex = selectedStoresList.findIndex((x) => x.id === s.id);
                    return (
                      <div
                        key={s.id}
                        role="button"
                        tabIndex={0}
                        className={`store-check-item ${checked ? "checked" : ""}`}
                        onClick={() => toggleStoreCheck(s.id)}
                        onKeyDown={(e) => {
                          if (e.key === "Enter" || e.key === " ") {
                            e.preventDefault();
                            toggleStoreCheck(s.id);
                          }
                        }}
                      >
                        {checked ? <CheckSquare size={16} color="var(--emerald)" /> : <Square size={16} />}
                        <div style={{ minWidth: 0, flex: 1 }}>
                          <div style={{ fontWeight: 700, fontSize: 12.5 }}>{s.name}</div>
                          <div className="faint" style={{ fontSize: 11 }}>
                            {s.channel} · {s.id}
                            {checked && sjIndex >= 0 ? ` · ${multiStoreSjNumbers[sjIndex]}` : ""}
                          </div>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>
            )}

            {config.kind === "GUDANG_SUPPLIER" && (
              <div className="field-group">
                <label className="field-label">Nama Supplier / Konveksi</label>
                <input
                  type="text"
                  className="input"
                  value={supplierName}
                  onChange={(e) => setSupplierName(e.target.value)}
                />
              </div>
            )}

            {config.kind === "GUDANG_TERIMA_RETUR" && (
              <div className="field-group">
                <label className="field-label">Toko Pengirim Retur</label>
                <select
                  className="select"
                  value={counterpartId}
                  onChange={(e) => setCounterpartId(e.target.value)}
                >
                  {activeStores.map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.name} ({s.channel})
                    </option>
                  ))}
                </select>
              </div>
            )}

            {config.kind === "STORE_MOVEMENT" && storeTab === "MUTASI" && (
              <div className="grid-2">
                <div className="field-group">
                  <label className="field-label">Arah Mutasi</label>
                  <select
                    className="select"
                    value={mutasiDirection}
                    onChange={(e) =>
                      setMutasiDirection(
                        e.target.value === "TRANSFER_IN" ? "TRANSFER_IN" : "TRANSFER_OUT"
                      )
                    }
                  >
                    <option value="TRANSFER_OUT">Mutasi Keluar (ke Toko Lain)</option>
                    <option value="TRANSFER_IN">Mutasi Masuk (dari Toko Lain)</option>
                  </select>
                </div>
                <div className="field-group">
                  <label className="field-label">
                    {mutasiDirection === "TRANSFER_OUT" ? "Toko Tujuan Mutasi" : "Toko Asal Mutasi"}
                  </label>
                  <select
                    className="select"
                    value={counterpartId}
                    onChange={(e) => setCounterpartId(e.target.value)}
                  >
                    {activeStores
                      .filter((s) => s.id !== config.store.id)
                      .map((s) => (
                        <option key={s.id} value={s.id}>
                          {s.name} ({s.channel})
                        </option>
                      ))}
                  </select>
                </div>
              </div>
            )}

            {config.kind === "STORE_MOVEMENT" && storeTab === "RETUR" && (
              <div className="banner banner-amber" style={{ fontSize: 12.5 }}>
                <div>
                  <strong>Tujuan Otomatis: Gudang HO (Pusat Distribusi)</strong>
                  <div>
                    Jenis dokumen dicatat sebagai <code>OUT_RETURN</code> ({sjNumber}).
                    {role === "SPG" && " Pengajuan SPG berstatus PENDING hingga disetujui Owner/SPV."}
                  </div>
                </div>
              </div>
            )}

            {config.kind === "STORE_MOVEMENT" && storeTab === "RETUR" && (
              <div className="field-group">
                <label className="field-label">Alasan Retur (Opsional)</label>
                <input
                  type="text"
                  className="input"
                  value={returnReason}
                  onChange={(e) => setReturnReason(e.target.value)}
                  placeholder="Misal: Ukuran menumpuk / Slow moving / Tukar artikel"
                />
              </div>
            )}

            {/* Multi-SKU & Size Items */}
            <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
              {!isEdit && !spgMode && (
                <BarcodeScannerBar
                  compact
                  onScan={handleBarcodeScan}
                  onUndo={handleUndoScan}
                  canUndo={scanUndoStack.length > 0}
                  lastScanLabel={lastScanLabel}
                  placeholder="Scan barcode SKU (USB/Bluetooth HID + Enter) atau klik Scan Kamera..."
                />
              )}

              <div className="row-between">
                <strong style={{ fontSize: 13.5 }}>
                  Daftar Item SKU / Artikel ({items.length} baris)
                </strong>
                {!isEdit && (
                  <button
                    type="button"
                    className="btn btn-sm btn-soft-emerald"
                    onClick={addItemRow}
                  >
                    <Plus size={14} />
                    + Tambah Varian SKU
                  </button>
                )}
              </div>

              {items.map((item, idx) => {
                const rowQty = parseLongInput(item.qtyText, 10_000_000);
                const rowPrice = parseLongInput(item.priceText, 100_000_000_000);
                const rowSub = rowQty * rowPrice;

                return (
                  <div key={item.id} className="sku-item-card">
                    <div className="row-between">
                      <span className="badge badge-neutral">Varian #{idx + 1}</span>
                      <div className="row-gap">
                        {rowSub > 0 && (
                          <span className="tabular" style={{ fontSize: 12.5, fontWeight: 700, color: "var(--emerald)" }}>
                            Subtotal: {formatRupiah(rowSub)}
                          </span>
                        )}
                        {!isEdit && items.length > 1 && (
                          <button
                            type="button"
                            className="btn btn-sm btn-soft-danger"
                            onClick={() => removeItemRow(item.id)}
                            aria-label={`Hapus baris ${idx + 1}`}
                          >
                            <Trash2 size={13} />
                          </button>
                        )}
                      </div>
                    </div>

                    {/* SKU + Size right beside SKU on every row */}
                    <div className="sku-size-row">
                      <div className="field-group">
                        <label className="field-label">SKU / Nama Artikel</label>
                        <input
                          type="text"
                          className="input"
                          value={item.sku}
                          onChange={(e) => handleSkuInputChange(item.id, e.target.value)}
                          placeholder="Contoh: A1BP8006WHTM"
                        />
                      </div>

                      <div className="field-group">
                        <label className="field-label">Size / Ukuran</label>
                        <select
                          className="select"
                          value={item.size}
                          onChange={(e) => updateItemRow(item.id, { size: e.target.value })}
                        >
                          {GARMENT_SIZES.map((sz) => (
                            <option key={sz} value={sz}>
                              {sz}
                            </option>
                          ))}
                        </select>
                      </div>
                    </div>

                    {item.sku.trim().length >= 3 && (() => {
                      const parsedInfo = parseSkuCode(item.sku);
                      const matchedArt = findArticleForSku(item.sku, articles);
                      const showManualCatColor =
                        !matchedArt &&
                        ((parsedInfo.categoryCode && !parsedInfo.isKnownCategory) ||
                          (parsedInfo.colorCode && !parsedInfo.isKnownColor));
                      return (
                        <div style={{ display: "flex", flexDirection: "column", gap: 6 }}>
                          <div className="row-between" style={{ gap: 8, flexWrap: "wrap", fontSize: 11.5 }}>
                            <div className="row-gap" style={{ gap: 6, flexWrap: "wrap" }}>
                              <span className={`badge ${matchedArt ? "badge-emerald" : "badge-indigo"}`}>
                                <Sparkles size={11} />
                                {matchedArt ? "Master SKU" : "Auto-Parse"}
                              </span>
                              {(item.categoryName || matchedArt?.categoryName || parsedInfo.categoryName) && (
                                <span className="badge badge-emerald" style={{ fontWeight: 700 }}>
                                  {item.categoryName || matchedArt?.categoryName || parsedInfo.categoryName}
                                </span>
                              )}
                              <span className="muted">
                                <strong>{matchedArt?.articleCode || parsedInfo.articleCode || item.sku.trim().toUpperCase()}</strong>
                                {(item.colorName || matchedArt?.colorName || parsedInfo.colorName)
                                  ? ` · ${item.colorName || matchedArt?.colorName || parsedInfo.colorName}`
                                  : ""}
                                {parsedInfo.size ? ` · ${parsedInfo.size}` : ""}
                              </span>
                            </div>
                            {!matchedArt && canQuickSaveArticle && (
                              <button
                                type="button"
                                className="btn btn-sm"
                                style={{ minHeight: 28, padding: "2px 8px", fontSize: 11 }}
                                disabled={quickSavingId === item.id}
                                onClick={() => handleQuickSaveArticle(item)}
                              >
                                <Database size={12} />
                                {quickSavingId === item.id ? "Menyimpan..." : "+ Simpan ke Master SKU"}
                              </button>
                            )}
                          </div>
                          {showManualCatColor && (
                            <div className="grid-2" style={{ gap: 8 }}>
                              {parsedInfo.categoryCode && !parsedInfo.isKnownCategory && (
                                <select
                                  className="select"
                                  style={{ minHeight: 34, fontSize: 12 }}
                                  value={item.categoryCode || parsedInfo.categoryCode}
                                  onChange={(e) => {
                                    const code = e.target.value;
                                    updateItemRow(item.id, {
                                      categoryCode: code,
                                      categoryName: SKU_CATEGORY_MAP[code] || code,
                                      namaBarang: SKU_CATEGORY_MAP[code] || code,
                                    });
                                  }}
                                >
                                  <option value={parsedInfo.categoryCode}>
                                    Kode {parsedInfo.categoryCode} (pilih kategori manual)
                                  </option>
                                  {Object.entries(SKU_CATEGORY_MAP).map(([c, lbl]) => (
                                    <option key={c} value={c}>
                                      {c} — {lbl}
                                    </option>
                                  ))}
                                </select>
                              )}
                              {parsedInfo.colorCode && !parsedInfo.isKnownColor && (
                                <select
                                  className="select"
                                  style={{ minHeight: 34, fontSize: 12 }}
                                  value={item.colorCode || parsedInfo.colorCode}
                                  onChange={(e) => {
                                    const code = e.target.value;
                                    updateItemRow(item.id, {
                                      colorCode: code,
                                      colorName: SKU_COLOR_MAP[code] || code,
                                    });
                                  }}
                                >
                                  <option value={parsedInfo.colorCode}>
                                    Warna {parsedInfo.colorCode} (pilih manual)
                                  </option>
                                  {Object.entries(SKU_COLOR_MAP).map(([c, lbl]) => (
                                    <option key={c} value={c}>
                                      {c} — {lbl}
                                    </option>
                                  ))}
                                </select>
                              )}
                            </div>
                          )}
                        </div>
                      );
                    })()}

                    {/* Store-only optional category & bucket */}
                    {!hideCategory && (
                      <div className="grid-2">
                        <div className="field-group">
                          <label className="field-label">Kategori Produk</label>
                          <select
                            className="select"
                            value={item.category}
                            onChange={(e) => {
                              const cat = e.target.value as ProductCategory;
                              updateItemRow(item.id, {
                                category: cat,
                                bucket: productCategoryDefaultBucket(cat),
                              });
                            }}
                          >
                            {(["SP", "H1", "COUNTER", "NEW_PRODUCT"] as ProductCategory[]).map((cat) => (
                              <option key={cat} value={cat}>
                                {productCategoryLabel(cat)}
                              </option>
                            ))}
                          </select>
                        </div>
                        <div className="field-group">
                          <label className="field-label">Jenis Stok</label>
                          <select
                            className="select"
                            value={item.bucket}
                            onChange={(e) =>
                              updateItemRow(item.id, { bucket: e.target.value as StockBucket })
                            }
                          >
                            <option value="REGULAR">Stok Reguler</option>
                            <option value="NEW">Barang Baru</option>
                          </select>
                        </div>
                      </div>
                    )}

                    {/* Qty & Unit Price */}
                    <div className="qty-price-row">
                      <div className="field-group">
                        <label className="field-label">Qty (pcs)</label>
                        <input
                          type="number"
                          min={1}
                          className="input tabular"
                          value={item.qtyText}
                          onChange={(e) => updateItemRow(item.id, { qtyText: e.target.value })}
                          placeholder="0"
                        />
                      </div>
                      <div className="field-group">
                        <label className="field-label">Harga Satuan (Rp)</label>
                        <input
                          type="number"
                          min={0}
                          className="input tabular"
                          value={item.priceText}
                          onChange={(e) => updateItemRow(item.id, { priceText: e.target.value })}
                          placeholder="Opsional, misal 150000"
                        />
                      </div>
                      {!isEdit && idx === items.length - 1 && (
                        <button
                          type="button"
                          className="btn btn-soft-emerald"
                          onClick={addItemRow}
                        >
                          <Plus size={14} />
                          Tambah Varian
                        </button>
                      )}
                    </div>
                  </div>
                );
              })}

              <div className="card-tint row-between">
                <div>
                  <span className="muted" style={{ fontSize: 12 }}>Total Keseluruhan: </span>
                  <strong className="tabular" style={{ fontSize: 15 }}>
                    {formatNumber(totalQty)} pcs
                  </strong>
                  {config.kind === "GUDANG_KIRIM" && selectedStoresList.length > 1 && (
                    <span className="faint" style={{ fontSize: 12 }}>
                      {" "}× {selectedStoresList.length} toko = {formatNumber(totalQty * selectedStoresList.length)} pcs keluar
                    </span>
                  )}
                </div>
                <strong className="tabular" style={{ fontSize: 15, color: "var(--emerald)" }}>
                  {totalValue > 0 ? formatRupiah(totalValue) : "Rp 0"}
                </strong>
              </div>
            </div>

            <div className="field-group">
              <label className="field-label">Catatan Tambahan</label>
              <input
                type="text"
                className="input"
                value={note}
                onChange={(e) => setNote(e.target.value)}
                placeholder="Nomor resi / nama kurir / keterangan..."
              />
            </div>

            {/* Inline Preview toggle */}
            {previewOpen && (
              <div className="card" style={{ background: "var(--bg-subtle)", display: "flex", flexDirection: "column", gap: 10 }}>
                <div className="row-between">
                  <div>
                    <strong>Pratinjau Surat Jalan · PT. IWAK BANDENG (IE-BE)</strong>
                    <div className="faint" style={{ fontSize: 11.5 }}>
                      No. SJ: <strong>{sjPreviewMeta.activeSj || "-"}</strong> · {formatDateDisplay(dateKey)} · Tujuan: {sjPreviewMeta.destLabel}
                    </div>
                  </div>
                  <div className="row-gap">
                    <button type="button" className="btn btn-sm" onClick={handleCopyShareText}>
                      <Copy size={13} />
                      Salin WA
                    </button>
                    <button type="button" className="btn btn-sm btn-primary" onClick={handlePrintSj}>
                      <Printer size={13} />
                      Cetak PDF/Print
                    </button>
                  </div>
                </div>

                <label
                  style={{
                    display: "inline-flex",
                    alignItems: "center",
                    gap: 8,
                    fontSize: 12,
                    fontWeight: 600,
                    cursor: "pointer",
                    userSelect: "none",
                  }}
                >
                  <input
                    type="checkbox"
                    checked={showSjPhotos}
                    onChange={(e) => setShowSjPhotos(e.target.checked)}
                    style={{ width: 16, height: 16, accentColor: "var(--emerald)" }}
                  />
                  Tampilkan foto produk saat cetak Surat Jalan (nonaktif = hemat tinta)
                </label>

                <div className="grid-2">
                  <div className="field-group">
                    <label className="field-label">Kota Surat</label>
                    <input
                      type="text"
                      className="input"
                      value={sjCity}
                      onChange={(e) => setSjCity(e.target.value)}
                      placeholder="Bekasi"
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">Ekspedisi (Override Opsional)</label>
                    <input
                      type="text"
                      className="input"
                      value={sjExpedition}
                      onChange={(e) => setSjExpedition(e.target.value)}
                      placeholder={sjPreviewMeta.autoExpedition || "Contoh: JNE Cargo / Baraka"}
                    />
                  </div>
                </div>

                <div className="grid-3">
                  <div className="field-group" style={{ gridColumn: "span 2" }}>
                    <div className="row-between" style={{ marginBottom: 4 }}>
                      <label className="field-label" style={{ margin: 0 }}>
                        Alamat / Kota Toko (Override khusus SJ ini)
                      </label>
                      {sjPreviewMeta.targetStoreObj && !sjPreviewMeta.hasMasterAddress && (
                        <button
                          type="button"
                          className="btn btn-sm"
                          style={{ minHeight: 24, padding: "2px 8px", fontSize: 11 }}
                          onClick={() => {
                            setQuickAddrText(sjPreviewMeta.targetStoreObj?.address || "");
                            setQuickAddrCity(sjPreviewMeta.targetStoreObj?.city || "");
                            setQuickAddrExp(sjPreviewMeta.targetStoreObj?.expeditionDefault || "");
                            setQuickAddrOpen((v) => !v);
                          }}
                        >
                          + Lengkapi Alamat Master
                        </button>
                      )}
                    </div>
                    <input
                      type="text"
                      className="input"
                      value={sjDestAddress}
                      onChange={(e) => setSjDestAddress(e.target.value)}
                      placeholder={
                        sjPreviewMeta.autoDestAddress ||
                        "Kosongkan untuk tampilkan nama toko saja (tanpa error)"
                      }
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">Discount (%, atau Rp)</label>
                    <input
                      type="text"
                      className="input"
                      value={sjDiscount}
                      onChange={(e) => setSjDiscount(e.target.value)}
                      placeholder="Contoh: 20% atau 50000"
                    />
                  </div>
                </div>

                {quickAddrOpen && sjPreviewMeta.targetStoreObj && (
                  <div className="card-tint" style={{ display: "flex", flexDirection: "column", gap: 8 }}>
                    <strong style={{ fontSize: 12 }}>
                      Lengkapi Alamat Master · {sjPreviewMeta.targetStoreObj.name}
                    </strong>
                    <div className="grid-3">
                      <input
                        type="text"
                        className="input"
                        placeholder="Alamat lengkap toko"
                        value={quickAddrText}
                        onChange={(e) => setQuickAddrText(e.target.value)}
                      />
                      <input
                        type="text"
                        className="input"
                        placeholder="Kota"
                        value={quickAddrCity}
                        onChange={(e) => setQuickAddrCity(e.target.value)}
                      />
                      <input
                        type="text"
                        className="input"
                        placeholder="Ekspedisi default"
                        value={quickAddrExp}
                        onChange={(e) => setQuickAddrExp(e.target.value)}
                      />
                    </div>
                    <div className="row-gap" style={{ justifyContent: "flex-end" }}>
                      <button
                        type="button"
                        className="btn btn-sm"
                        onClick={() => setQuickAddrOpen(false)}
                      >
                        Batal
                      </button>
                      <button
                        type="button"
                        className="btn btn-sm btn-primary"
                        disabled={quickAddrSaving}
                        onClick={handleSaveQuickAddress}
                      >
                        {quickAddrSaving ? "Menyimpan..." : "Simpan ke Master Toko"}
                      </button>
                    </div>
                  </div>
                )}

                <div className="grid-3">
                  <div className="field-group">
                    <label className="field-label">DIBUAT OLEH</label>
                    <input
                      type="text"
                      className="input"
                      value={sjMaker}
                      onChange={(e) => setSjMaker(e.target.value)}
                      placeholder="SYAEFUL"
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">DISETUJUI</label>
                    <input
                      type="text"
                      className="input"
                      value={sjApprover}
                      onChange={(e) => setSjApprover(e.target.value)}
                      placeholder="JAJAT"
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">SPG</label>
                    <input
                      type="text"
                      className="input"
                      value={sjSpg}
                      onChange={(e) => setSjSpg(e.target.value)}
                      placeholder={sjPreviewMeta.autoSpgName || "Nama SPG penerima"}
                    />
                  </div>
                </div>

                <div className="table-wrap" style={{ maxHeight: 220, overflowY: "auto" }}>
                  <table className="data-table">
                    <thead>
                      <tr>
                        {showSjPhotos && <th className="c" style={{ width: 46 }}>Foto</th>}
                        <th>Artikel / Barang</th>
                        <th className="c">Warna</th>
                        <th className="c">S</th>
                        <th className="c">M</th>
                        <th className="c">L</th>
                        <th className="c">XL</th>
                        <th className="c">2XL</th>
                        <th className="r">JML</th>
                        <th className="r">Harga</th>
                      </tr>
                    </thead>
                    <tbody>
                      {previewMatrixRows.map((row) => {
                        const extras = Object.entries(row.extraSizes)
                          .filter(([, q]) => q > 0)
                          .map(([sz, q]) => `${sz}:${q}`)
                          .join(" ");
                        return (
                          <tr key={row.key}>
                            {showSjPhotos && (
                              <td className="c">
                                <div style={{ display: "inline-flex", justifyContent: "center" }}>
                                  <ArticlePhotoThumb
                                    src={row.photoSrc}
                                    alt={row.artikel}
                                    size={30}
                                  />
                                </div>
                              </td>
                            )}
                            <td>
                              <strong>{row.artikel}</strong>
                              <div className="faint" style={{ fontSize: 10.5 }}>
                                {row.namaBarang}
                                {extras ? ` (${extras})` : ""}
                              </div>
                            </td>
                            <td className="c">{row.warna || "-"}</td>
                            <td className="c tabular">{row.qtyS || ""}</td>
                            <td className="c tabular">{row.qtyM || ""}</td>
                            <td className="c tabular">{row.qtyL || ""}</td>
                            <td className="c tabular">{row.qtyXL || ""}</td>
                            <td className="c tabular">{row.qty2XL || ""}</td>
                            <td className="r tabular"><strong>{formatNumber(row.jml)}</strong></td>
                            <td className="r tabular">{row.harga > 0 ? formatNumber(row.harga) : "-"}</td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>

                <div style={{ fontSize: 12, display: "flex", flexDirection: "column", gap: 2 }}>
                  <div className="row-between">
                    <span className="muted">Subtotal ({formatNumber(previewMatrixRows.reduce((s, r) => s + r.jml, 0))} pcs)</span>
                    <strong className="tabular">{formatRupiah(previewGrossTotal)}</strong>
                  </div>
                  {previewDiscountInfo.discountAmount > 0 && (
                    <div className="row-between">
                      <span className="muted">Discount ({previewDiscountInfo.label})</span>
                      <span className="tabular" style={{ color: "var(--red)" }}>
                        -{formatRupiah(previewDiscountInfo.discountAmount)}
                      </span>
                    </div>
                  )}
                  <div className="row-between">
                    <strong>NETTO</strong>
                    <strong className="tabular" style={{ color: "var(--emerald)" }}>
                      {formatRupiah(previewDiscountInfo.nettoAmount)}
                    </strong>
                  </div>
                  <div className="faint" style={{ fontSize: 11, fontStyle: "italic" }}>
                    Terbilang: {terbilangRupiah(previewDiscountInfo.nettoAmount)}
                  </div>
                </div>
              </div>
            )}
          </div>

          <div className="modal-footer">
            <button
              type="button"
              className="btn"
              onClick={() => setPreviewOpen((v) => !v)}
            >
              <Printer size={15} />
              {previewOpen ? "Tutup Pratinjau SJ" : "Pratinjau / Cetak SJ"}
            </button>
            <button type="button" className="btn" onClick={onClose}>
              Batal
            </button>
            <button type="submit" className="btn btn-primary" disabled={saving}>
              {saving ? "Menyimpan..." : isEdit ? "Simpan Perubahan" : "Simpan Transaksi"}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
