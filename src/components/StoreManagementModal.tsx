import { Edit3, MapPin, Plus, Store, Trash2, X } from "lucide-react";
import { useMemo, useState } from "react";
import type { BulkStoreDraft, SalesChannel, StoreOutlet } from "../types/models";
import { channelDisplayName } from "../types/models";
import { deleteStore, saveStore, saveStoresBulk } from "../services/kasirRepository";
import { formatCompactRupiah, formatNumber } from "../utils/formatters";
import { formatStoreAddressLine } from "../services/storeAddressService";

interface StoreManagementModalProps {
  ownerUid: string;
  initialChannel: SalesChannel;
  stores: StoreOutlet[];
  onClose: () => void;
  onNotify: (msg: string, kind?: "success" | "error") => void;
  onAddressUpdated?: () => void;
}

export function StoreManagementModal({
  ownerUid,
  initialChannel,
  stores,
  onClose,
  onNotify,
  onAddressUpdated,
}: StoreManagementModalProps) {
  const [channel, setChannel] = useState<SalesChannel>(initialChannel);
  const [mode, setMode] = useState<"SINGLE" | "BULK">("SINGLE");
  const [editingId, setEditingId] = useState<string | null>(null);
  const [customId, setCustomId] = useState("");
  const [storeCode, setStoreCode] = useState("");
  const [name, setName] = useState("");
  const [spgName, setSpgName] = useState("");
  const [address, setAddress] = useState("");
  const [city, setCity] = useState("");
  const [expeditionDefault, setExpeditionDefault] = useState("");
  const [regStock, setRegStock] = useState("0");
  const [newStock, setNewStock] = useState("0");
  const [targetRev, setTargetRev] = useState("0");
  const [active, setActive] = useState(true);
  const [bulkText, setBulkText] = useState("");
  const [busy, setBusy] = useState(false);

  const channelStores = useMemo(
    () =>
      stores
        .filter((s) => s.channel === channel)
        .sort((a, b) => a.name.toLowerCase().localeCompare(b.name.toLowerCase())),
    [stores, channel]
  );

  const resetForm = () => {
    setEditingId(null);
    setCustomId("");
    setStoreCode("");
    setName("");
    setSpgName("");
    setAddress("");
    setCity("");
    setExpeditionDefault("");
    setRegStock("0");
    setNewStock("0");
    setTargetRev("0");
    setActive(true);
  };

  const loadStore = (s: StoreOutlet) => {
    setMode("SINGLE");
    setEditingId(s.id);
    setChannel(s.channel);
    setStoreCode(s.storeCode ?? "");
    setName(s.name);
    setSpgName(s.spgName);
    setAddress(s.address ?? "");
    setCity(s.city);
    setExpeditionDefault(s.expeditionDefault ?? "");
    setRegStock(String(s.initialStockRegular));
    setNewStock(String(s.initialStockNew));
    setTargetRev(String(s.targetRevenue));
    setActive(s.active);
  };

  const handleSaveSingle = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    try {
      const res = await saveStore(ownerUid, {
        existingId: editingId,
        channel,
        name,
        storeCode,
        address,
        expeditionDefault,
        spgName,
        city,
        initialStockRegular: Number(regStock) || 0,
        initialStockNew: Number(newStock) || 0,
        targetRevenue: Number(targetRev) || 0,
        targetQty: 0,
        active,
        customStoreId: editingId ? undefined : customId,
      });
      if (onAddressUpdated) onAddressUpdated();
      onNotify(
        res.addressSyncedToCloud
          ? editingId
            ? "Data & alamat toko diperbarui ke Firestore."
            : "Toko baru ditambahkan ke Firestore."
          : "Data toko tersimpan; alamat pengiriman disimpan di cache lokal (deploy rules terbaru untuk sinkronisasi cloud).",
        "success"
      );
      resetForm();
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal menyimpan toko.", "error");
    } finally {
      setBusy(false);
    }
  };

  const handleSaveBulk = async (e: React.FormEvent) => {
    e.preventDefault();
    const lines = bulkText
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter(Boolean);
    const drafts: BulkStoreDraft[] = lines.map((line) => {
      const parts = line.split(/[|,;]/).map((p) => p.trim());
      return {
        name: parts[0] || "",
        targetRevenue: Number(parts[1]) || 0,
        initialStockRegular: Number(parts[2]) || 0,
        initialStockNew: Number(parts[3]) || 0,
        contactEmail: "",
        contactPhone: "",
        channel,
      };
    });
    setBusy(true);
    try {
      const added = await saveStoresBulk(ownerUid, channel, drafts, 0, 0, 0);
      setBulkText("");
      onNotify(`${added} cabang baru berhasil diimpor.`, "success");
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal impor massal.", "error");
    } finally {
      setBusy(false);
    }
  };

  const handleDelete = async (s: StoreOutlet) => {
    if (!window.confirm(`Hapus permanen toko "${s.name}"?`)) return;
    setBusy(true);
    try {
      await deleteStore(ownerUid, s.id);
      if (onAddressUpdated) onAddressUpdated();
      onNotify(`Toko "${s.name}" dihapus.`, "success");
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal menghapus toko.", "error");
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="modal-backdrop">
      <div className="modal-card wide">
        <div className="modal-header">
          <div className="row-gap">
            <Store size={18} color="var(--emerald)" />
            <strong style={{ fontSize: 16 }}>Master Alamat Toko & Cabang</strong>
          </div>
          <button type="button" className="btn-icon" onClick={onClose} aria-label="Tutup">
            <X size={18} />
          </button>
        </div>

        <div className="modal-body">
          <div className="row-between">
            <div className="chip-row">
              {(["RAMAYANA", "MATAHARI"] as SalesChannel[]).map((ch) => (
                <button
                  key={ch}
                  type="button"
                  className={`chip-btn ${channel === ch ? "active" : ""}`}
                  onClick={() => setChannel(ch)}
                >
                  {channelDisplayName(ch)}
                </button>
              ))}
            </div>
            <div className="chip-row">
              <button
                type="button"
                className={`chip-btn ${mode === "SINGLE" ? "active-indigo" : ""}`}
                onClick={() => setMode("SINGLE")}
              >
                Form Satuan
              </button>
              <button
                type="button"
                className={`chip-btn ${mode === "BULK" ? "active-indigo" : ""}`}
                onClick={() => setMode("BULK")}
              >
                Tambah Banyak (Bulk)
              </button>
            </div>
          </div>

          {mode === "SINGLE" ? (
            <form className="card-tint" onSubmit={handleSaveSingle} style={{ display: "flex", flexDirection: "column", gap: 10 }}>
              <div className="row-between">
                <strong style={{ fontSize: 13.5 }}>
                  {editingId ? `Edit Cabang (${editingId})` : "Tambah Cabang Baru"}
                </strong>
                {editingId && (
                  <button type="button" className="btn btn-sm" onClick={resetForm}>
                    Batal Edit
                  </button>
                )}
              </div>

              <div className="grid-3">
                <div className="field-group">
                  <label className="field-label">Kode Toko (storeCode)</label>
                  <input
                    type="text"
                    className="input"
                    value={storeCode}
                    onChange={(e) => setStoreCode(e.target.value.toUpperCase())}
                    placeholder="Misal: RMY-MKS"
                  />
                </div>
                <div className="field-group">
                  <label className="field-label">Nama Cabang (storeName)</label>
                  <input
                    type="text"
                    className="input"
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    placeholder="Misal: Ramayana Makassar"
                    required
                  />
                </div>
                {!editingId ? (
                  <div className="field-group">
                    <label className="field-label">Custom ID (Opsional)</label>
                    <input
                      type="text"
                      className="input"
                      value={customId}
                      onChange={(e) => setCustomId(e.target.value)}
                      placeholder="Kosongkan = otomatis"
                    />
                  </div>
                ) : (
                  <div className="field-group">
                    <label className="field-label">Nama SPG Utama</label>
                    <input
                      type="text"
                      className="input"
                      value={spgName}
                      onChange={(e) => setSpgName(e.target.value)}
                    />
                  </div>
                )}
              </div>

              <div className="grid-3">
                <div className="field-group" style={{ gridColumn: "span 2" }}>
                  <label className="field-label">
                    <MapPin size={12} style={{ verticalAlign: "middle", marginRight: 4 }} />
                    Alamat Pengiriman Lengkap (untuk Surat Jalan)
                  </label>
                  <input
                    type="text"
                    className="input"
                    value={address}
                    onChange={(e) => setAddress(e.target.value)}
                    placeholder="Jl. Contoh No. 12, Mall / Gedung, Kec."
                  />
                </div>
                <div className="field-group">
                  <label className="field-label">Kota</label>
                  <input
                    type="text"
                    className="input"
                    value={city}
                    onChange={(e) => setCity(e.target.value)}
                    placeholder="Misal: Bekasi / Makassar"
                  />
                </div>
              </div>

              <div className="grid-3">
                <div className="field-group">
                  <label className="field-label">Ekspedisi Default</label>
                  <input
                    type="text"
                    className="input"
                    value={expeditionDefault}
                    onChange={(e) => setExpeditionDefault(e.target.value)}
                    placeholder="Misal: JNE Cargo / Baraka / Kurir Toko"
                  />
                </div>
                {!editingId && (
                  <div className="field-group">
                    <label className="field-label">Nama SPG Utama</label>
                    <input
                      type="text"
                      className="input"
                      value={spgName}
                      onChange={(e) => setSpgName(e.target.value)}
                    />
                  </div>
                )}
                <div className="field-group">
                  <label className="field-label">Target Omzet Bulanan (Rp)</label>
                  <input
                    type="number"
                    min={0}
                    className="input tabular"
                    value={targetRev}
                    onChange={(e) => setTargetRev(e.target.value)}
                  />
                </div>
              </div>

              <div className="grid-2">
                <div className="field-group">
                  <label className="field-label">Stok Awal Reguler</label>
                  <input
                    type="number"
                    min={0}
                    className="input tabular"
                    value={regStock}
                    onChange={(e) => setRegStock(e.target.value)}
                  />
                </div>
                <div className="field-group">
                  <label className="field-label">Stok Awal Barang Baru</label>
                  <input
                    type="number"
                    min={0}
                    className="input tabular"
                    value={newStock}
                    onChange={(e) => setNewStock(e.target.value)}
                  />
                </div>
              </div>

              <div className="row-between">
                <label className="row-gap" style={{ fontSize: 12.5, cursor: "pointer" }}>
                  <input
                    type="checkbox"
                    checked={active}
                    onChange={(e) => setActive(e.target.checked)}
                  />
                  Toko Aktif
                </label>
                <button type="submit" className="btn btn-sm btn-primary" disabled={busy}>
                  <Plus size={14} />
                  {editingId ? "Simpan Perubahan" : "Tambah Cabang"}
                </button>
              </div>
            </form>
          ) : (
            <form className="card-tint" onSubmit={handleSaveBulk} style={{ display: "flex", flexDirection: "column", gap: 10 }}>
              <div className="field-group">
                <label className="field-label">
                  Daftar Cabang (1 baris = 1 toko, opsional pisah | : Nama | Target | StokReg | StokBaru)
                </label>
                <textarea
                  className="textarea"
                  value={bulkText}
                  onChange={(e) => setBulkText(e.target.value)}
                  placeholder={"Ramayana Cibinong | 50000000 | 120 | 30\nRamayana Depok | 45000000 | 100 | 20"}
                />
              </div>
              <div style={{ display: "flex", justifyContent: "flex-end" }}>
                <button type="submit" className="btn btn-sm btn-primary" disabled={busy}>
                  Impor Semua Cabang ke {channelDisplayName(channel)}
                </button>
              </div>
            </form>
          )}

          <div className="table-wrap" style={{ maxHeight: 320, overflowY: "auto" }}>
            <table className="data-table">
              <thead>
                <tr>
                  <th>Kode / Nama Cabang</th>
                  <th>Alamat & Ekspedisi</th>
                  <th>SPG</th>
                  <th className="r">Stok Awal</th>
                  <th className="r">Target</th>
                  <th className="c">Status</th>
                  <th className="r">Aksi</th>
                </tr>
              </thead>
              <tbody>
                {channelStores.map((s) => {
                  const addrLine = formatStoreAddressLine(s);
                  return (
                    <tr key={s.id}>
                      <td>
                        <strong>{s.name}</strong>
                        <div className="faint" style={{ fontSize: 11 }}>
                          {s.storeCode ? `${s.storeCode} · ` : ""}
                          {s.id}
                        </div>
                      </td>
                      <td style={{ maxWidth: 240 }}>
                        {addrLine ? (
                          <div style={{ fontSize: 12 }}>{addrLine}</div>
                        ) : (
                          <span className="badge badge-amber">Alamat belum diisi</span>
                        )}
                        {s.expeditionDefault && (
                          <div className="faint" style={{ fontSize: 11 }}>
                            Eks: {s.expeditionDefault}
                          </div>
                        )}
                      </td>
                      <td>{s.spgName || "-"}</td>
                      <td className="r tabular">
                        {formatNumber(s.initialStockRegular + s.initialStockNew)}
                      </td>
                      <td className="r tabular">{formatCompactRupiah(s.targetRevenue)}</td>
                      <td className="c">
                        <span className={`badge ${s.active ? "badge-emerald" : "badge-neutral"}`}>
                          {s.active ? "Aktif" : "Nonaktif"}
                        </span>
                      </td>
                      <td className="r">
                        <div className="row-gap" style={{ justifyContent: "flex-end" }}>
                          <button type="button" className="btn btn-sm" onClick={() => loadStore(s)}>
                            <Edit3 size={13} />
                          </button>
                          <button
                            type="button"
                            className="btn btn-sm btn-soft-danger"
                            onClick={() => handleDelete(s)}
                            disabled={busy}
                          >
                            <Trash2 size={13} />
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>

        <div className="modal-footer">
          <button type="button" className="btn btn-primary" onClick={onClose}>
            Tutup
          </button>
        </div>
      </div>
    </div>
  );
}
