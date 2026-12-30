import { Edit3, Plus, RotateCcw, Trash2, X } from "lucide-react";
import { useMemo, useState } from "react";
import type { DiscountScheme } from "../types/models";
import {
  computeSchemeEffectivePercent,
  computeSchemeNetAmount,
  formatDiscountLabel,
  resolveDiscountSchemes,
} from "../types/models";
import {
  deleteDiscountScheme,
  resetDiscountSchemesToDefaults,
  saveDiscountScheme,
} from "../services/kasirRepository";
import { formatRupiah } from "../utils/formatters";

interface DiscountConfigModalProps {
  ownerUid: string;
  schemes: DiscountScheme[];
  onClose: () => void;
  onNotify: (msg: string, kind?: "success" | "error") => void;
}

export function DiscountConfigModal({
  ownerUid,
  schemes,
  onClose,
  onNotify,
}: DiscountConfigModalProps) {
  const resolved = useMemo(
    () => resolveDiscountSchemes(schemes, ownerUid),
    [schemes, ownerUid]
  );

  const [editingId, setEditingId] = useState<string | null>(null);
  const [label, setLabel] = useState("");
  const [firstPct, setFirstPct] = useState("20");
  const [secondPct, setSecondPct] = useState("0");
  const [description, setDescription] = useState("");
  const [sortOrder, setSortOrder] = useState("10");
  const [active, setActive] = useState(true);
  const [busy, setBusy] = useState(false);

  const p1 = Math.max(0, Math.min(100, Number(firstPct) || 0));
  const p2 = Math.max(0, Math.min(100, Number(secondPct) || 0));
  const autoLabel = label.trim() || formatDiscountLabel(p1, p2);
  const sampleNet = computeSchemeNetAmount(100_000, p1, p2);
  const effPct = computeSchemeEffectivePercent(p1, p2);

  const loadForEdit = (s: DiscountScheme) => {
    setEditingId(s.id);
    setLabel(s.label);
    setFirstPct(String(s.firstPct));
    setSecondPct(String(s.secondPct));
    setDescription(s.description);
    setSortOrder(String(s.sortOrder));
    setActive(s.active);
  };

  const resetForm = () => {
    setEditingId(null);
    setLabel("");
    setFirstPct("20");
    setSecondPct("0");
    setDescription("");
    setSortOrder(String(resolved.length + 1));
    setActive(true);
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    try {
      await saveDiscountScheme(ownerUid, {
        existingId: editingId,
        label: autoLabel,
        firstPct: p1,
        secondPct: p2,
        description,
        active,
        sortOrder: Math.max(0, Math.round(Number(sortOrder) || 0)),
      });
      onNotify(`Skema diskon "${autoLabel}" tersimpan.`, "success");
      resetForm();
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal menyimpan skema diskon.", "error");
    } finally {
      setBusy(false);
    }
  };

  const handleToggle = async (s: DiscountScheme) => {
    setBusy(true);
    try {
      await saveDiscountScheme(ownerUid, {
        existingId: s.id,
        label: s.label,
        firstPct: s.firstPct,
        secondPct: s.secondPct,
        description: s.description,
        active: !s.active,
        sortOrder: s.sortOrder,
      });
      onNotify(`Skema "${s.label}" ${!s.active ? "diaktifkan" : "dinonaktifkan"}.`, "success");
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal memperbarui skema.", "error");
    } finally {
      setBusy(false);
    }
  };

  const handleDelete = async (s: DiscountScheme) => {
    if (!window.confirm(`Hapus skema diskon "${s.label}"?`)) return;
    setBusy(true);
    try {
      await deleteDiscountScheme(ownerUid, s.id);
      onNotify(`Skema "${s.label}" dihapus.`, "success");
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal menghapus skema.", "error");
    } finally {
      setBusy(false);
    }
  };

  const handleResetDefaults = async () => {
    if (!window.confirm("Kembalikan daftar skema diskon ke bawaan standar?")) return;
    setBusy(true);
    try {
      await resetDiscountSchemesToDefaults(ownerUid);
      resetForm();
      onNotify("Skema diskon dikembalikan ke default.", "success");
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal mereset skema.", "error");
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="modal-backdrop">
      <div className="modal-card wide">
        <div className="modal-header">
          <div>
            <strong style={{ fontSize: 16 }}>Konfigurasi Skema Diskon</strong>
            <div className="muted" style={{ fontSize: 12 }}>
              Owner & SPV dapat menambah, mengubah, mengaktifkan, atau menyusun diskon bertingkat.
            </div>
          </div>
          <button type="button" className="btn-icon" onClick={onClose} aria-label="Tutup">
            <X size={18} />
          </button>
        </div>

        <div className="modal-body">
          <form className="card-tint" onSubmit={handleSave} style={{ display: "flex", flexDirection: "column", gap: 10 }}>
            <div className="row-between">
              <strong style={{ fontSize: 13.5 }}>
                {editingId ? "Edit Skema Diskon" : "Tambah Skema Diskon Baru"}
              </strong>
              {editingId && (
                <button type="button" className="btn btn-sm" onClick={resetForm}>
                  Batal Edit
                </button>
              )}
            </div>

            <div className="grid-3">
              <div className="field-group">
                <label className="field-label">Diskon ke-1 (%)</label>
                <input
                  type="number"
                  min={0}
                  max={100}
                  className="input tabular"
                  value={firstPct}
                  onChange={(e) => setFirstPct(e.target.value)}
                />
              </div>
              <div className="field-group">
                <label className="field-label">Diskon Bertingkat ke-2 (%)</label>
                <input
                  type="number"
                  min={0}
                  max={100}
                  className="input tabular"
                  value={secondPct}
                  onChange={(e) => setSecondPct(e.target.value)}
                />
              </div>
              <div className="field-group">
                <label className="field-label">Urutan Tampil</label>
                <input
                  type="number"
                  min={0}
                  className="input tabular"
                  value={sortOrder}
                  onChange={(e) => setSortOrder(e.target.value)}
                />
              </div>
            </div>

            <div className="grid-2">
              <div className="field-group">
                <label className="field-label">Label Tombol (otomatis jika kosong)</label>
                <input
                  type="text"
                  className="input"
                  value={label}
                  onChange={(e) => setLabel(e.target.value)}
                  placeholder={formatDiscountLabel(p1, p2)}
                />
              </div>
              <div className="field-group">
                <label className="field-label">Keterangan</label>
                <input
                  type="text"
                  className="input"
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  placeholder="Contoh: Promo Akhir Tahun Ramayana"
                />
              </div>
            </div>

            <div className="row-between">
              <div className="muted" style={{ fontSize: 12.5 }}>
                Simulasi Rp 100.000 → <strong style={{ color: "var(--emerald)" }}>{formatRupiah(sampleNet)}</strong>{" "}
                (Efektif {effPct.toFixed(1)}%)
              </div>
              <div className="row-gap">
                <label className="row-gap" style={{ fontSize: 12.5, cursor: "pointer" }}>
                  <input
                    type="checkbox"
                    checked={active}
                    onChange={(e) => setActive(e.target.checked)}
                  />
                  Aktif
                </label>
                <button type="submit" className="btn btn-primary btn-sm" disabled={busy}>
                  <Plus size={14} />
                  {editingId ? "Simpan Perubahan" : "Simpan Skema"}
                </button>
              </div>
            </div>
          </form>

          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Urutan</th>
                  <th>Label</th>
                  <th>Aturan</th>
                  <th>Keterangan</th>
                  <th className="c">Status</th>
                  <th className="r">Aksi</th>
                </tr>
              </thead>
              <tbody>
                {resolved.map((s) => (
                  <tr key={s.id}>
                    <td className="tabular">{s.sortOrder}</td>
                    <td>
                      <strong>{s.label}</strong>
                    </td>
                    <td className="tabular">
                      {s.secondPct > 0 ? `${s.firstPct}% + ${s.secondPct}%` : `${s.firstPct}%`}
                    </td>
                    <td>{s.description || "-"}</td>
                    <td className="c">
                      <button
                        type="button"
                        className={`badge ${s.active ? "badge-emerald" : "badge-neutral"}`}
                        style={{ border: "none", cursor: "pointer" }}
                        onClick={() => handleToggle(s)}
                        disabled={busy}
                      >
                        {s.active ? "Aktif" : "Nonaktif"}
                      </button>
                    </td>
                    <td className="r">
                      <div className="row-gap" style={{ justifyContent: "flex-end" }}>
                        <button
                          type="button"
                          className="btn btn-sm"
                          onClick={() => loadForEdit(s)}
                        >
                          <Edit3 size={13} />
                        </button>
                        {!s.id.startsWith("default_") && (
                          <button
                            type="button"
                            className="btn btn-sm btn-soft-danger"
                            onClick={() => handleDelete(s)}
                            disabled={busy}
                          >
                            <Trash2 size={13} />
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>

        <div className="modal-footer">
          <button
            type="button"
            className="btn btn-sm"
            disabled={busy}
            onClick={handleResetDefaults}
          >
            <RotateCcw size={14} />
            Reset Default
          </button>
          <button type="button" className="btn btn-primary" onClick={onClose}>
            Selesai
          </button>
        </div>
      </div>
    </div>
  );
}
