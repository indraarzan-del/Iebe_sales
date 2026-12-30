import { CheckSquare, Download, LogOut, Moon, Plus, Settings, Square, Sun, Trash2, Users, X } from "lucide-react";
import { useState } from "react";
import type {
  AccessRole,
  StoreOutlet,
  ThemeMode,
  UserProfile,
  WorkspaceRole,
} from "../types/models";
import {
  addSpgEmail,
  removeSpgEmail,
  updateStoreSettings,
} from "../services/kasirRepository";

interface SettingsModalProps {
  ownerUid: string;
  role: WorkspaceRole;
  userEmail: string;
  profile: UserProfile | null;
  stores: StoreOutlet[];
  theme: ThemeMode;
  onToggleTheme: () => void;
  canInstallPwa: boolean;
  onInstallPwa: () => void;
  onSignOut: () => void;
  onClose: () => void;
  onNotify: (msg: string, kind?: "success" | "error") => void;
  hideSpgQuickInput?: boolean;
  onToggleHideSpgQuickInput?: (next: boolean) => void;
}

export function SettingsModal({
  ownerUid,
  role,
  userEmail,
  profile,
  stores,
  theme,
  onToggleTheme,
  canInstallPwa,
  onInstallPwa,
  onSignOut,
  onClose,
  onNotify,
  hideSpgQuickInput = false,
  onToggleHideSpgQuickInput,
}: SettingsModalProps) {
  const isOwner = role === "OWNER";

  const [storeName, setStoreName] = useState(profile?.storeName || "IE-BE Sales");
  const [dailyTarget, setDailyTarget] = useState(String(profile?.dailyTarget || 0));
  const [gudangInit, setGudangInit] = useState(String(profile?.gudangInitialStock || 0));
  const [ramayanaNote, setRamayanaNote] = useState(profile?.ramayanaNote || "");
  const [matahariNote, setMatahariNote] = useState(profile?.matahariNote || "");

  const [inviteEmail, setInviteEmail] = useState("");
  const [inviteRole, setInviteRole] = useState<AccessRole>("SPG");
  const [inviteStores, setInviteStores] = useState<string[]>([]);
  const [busy, setBusy] = useState(false);

  const handleSaveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    try {
      await updateStoreSettings(ownerUid, {
        storeName,
        dailyTarget: Number(dailyTarget) || 0,
        gudangInitialStock: Number(gudangInit) || 0,
        ramayanaNote,
        matahariNote,
      });
      onNotify("Pengaturan workspace berhasil disimpan.", "success");
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal menyimpan pengaturan.", "error");
    } finally {
      setBusy(false);
    }
  };

  const handleAddInvite = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    try {
      await addSpgEmail(
        ownerUid,
        inviteEmail,
        inviteRole === "GUDANG" ? [] : inviteStores,
        inviteRole,
        profile?.displayName || ""
      );
      setInviteEmail("");
      setInviteStores([]);
      onNotify("Akses anggota tim berhasil disimpan.", "success");
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal menambahkan akses.", "error");
    } finally {
      setBusy(false);
    }
  };

  const handleRemoveInvite = async (email: string) => {
    if (!window.confirm(`Cabut akses untuk ${email}?`)) return;
    setBusy(true);
    try {
      await removeSpgEmail(ownerUid, email);
      onNotify(`Akses ${email} dicabut.`, "success");
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal menghapus akses.", "error");
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="modal-backdrop">
      <div className="modal-card wide">
        <div className="modal-header">
          <div className="row-gap">
            <Settings size={18} color="var(--emerald)" />
            <strong style={{ fontSize: 16 }}>Pengaturan & Akses Akun</strong>
          </div>
          <button type="button" className="btn-icon" onClick={onClose} aria-label="Tutup">
            <X size={18} />
          </button>
        </div>

        <div className="modal-body">
          {/* Account & App Appearance */}
          <div className="card-tint row-between">
            <div>
              <div style={{ fontWeight: 700 }}>{userEmail}</div>
              <div className="row-gap" style={{ marginTop: 4 }}>
                <span className="badge badge-emerald">Role: {role}</span>
                <span className="faint" style={{ fontSize: 12 }}>
                  Terhubung ke Firestore Live
                </span>
              </div>
            </div>
            <div className="row-gap">
              <button type="button" className="btn btn-sm" onClick={onToggleTheme}>
                {theme === "dark" ? <Sun size={14} /> : <Moon size={14} />}
                {theme === "dark" ? "Mode Terang" : "Mode Gelap"}
              </button>
              {canInstallPwa && (
                <button type="button" className="btn btn-sm btn-soft-emerald" onClick={onInstallPwa}>
                  <Download size={14} />
                  Install PWA
                </button>
              )}
              <button type="button" className="btn btn-sm btn-soft-danger" onClick={onSignOut}>
                <LogOut size={14} />
                Keluar
              </button>
            </div>
          </div>

          {isOwner && onToggleHideSpgQuickInput && (
            <div className="card-tint row-between" style={{ gap: 12 }}>
              <div>
                <div style={{ fontWeight: 700, fontSize: 13.5 }}>
                  Flag Tampilan Sederhana (hideSpgQuickInput)
                </div>
                <div className="muted" style={{ fontSize: 12 }}>
                  Sembunyikan menu "Input Jual" di navigasi &amp; tombol "Scan Cepat" pada form Input Penjualan Harian (otomatis aktif untuk role SPG).
                </div>
              </div>
              <button
                type="button"
                className={`btn btn-sm ${hideSpgQuickInput ? "btn-primary" : ""}`}
                onClick={() => onToggleHideSpgQuickInput(!hideSpgQuickInput)}
              >
                {hideSpgQuickInput ? <CheckSquare size={14} /> : <Square size={14} />}
                {hideSpgQuickInput ? "Aktif" : "Nonaktif"}
              </button>
            </div>
          )}

          {isOwner && (
            <>
              <form className="card" onSubmit={handleSaveProfile} style={{ display: "flex", flexDirection: "column", gap: 10 }}>
                <strong style={{ fontSize: 14 }}>Profil Usaha & Saldo Awal Gudang</strong>
                <div className="grid-3">
                  <div className="field-group">
                    <label className="field-label">Nama Workspace</label>
                    <input
                      type="text"
                      className="input"
                      value={storeName}
                      onChange={(e) => setStoreName(e.target.value)}
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">Target Omzet Harian (Rp)</label>
                    <input
                      type="number"
                      min={0}
                      className="input tabular"
                      value={dailyTarget}
                      onChange={(e) => setDailyTarget(e.target.value)}
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">Stok Awal Profil Gudang (pcs)</label>
                    <input
                      type="number"
                      min={0}
                      className="input tabular"
                      value={gudangInit}
                      onChange={(e) => setGudangInit(e.target.value)}
                    />
                  </div>
                </div>
                <div className="grid-2">
                  <div className="field-group">
                    <label className="field-label">Catatan Sheet Ramayana</label>
                    <input
                      type="text"
                      className="input"
                      value={ramayanaNote}
                      onChange={(e) => setRamayanaNote(e.target.value)}
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">Catatan Sheet Matahari</label>
                    <input
                      type="text"
                      className="input"
                      value={matahariNote}
                      onChange={(e) => setMatahariNote(e.target.value)}
                    />
                  </div>
                </div>
                <div style={{ display: "flex", justifyContent: "flex-end" }}>
                  <button type="submit" className="btn btn-sm btn-primary" disabled={busy}>
                    Simpan Profil Workspace
                  </button>
                </div>
              </form>

              <form className="card" onSubmit={handleAddInvite} style={{ display: "flex", flexDirection: "column", gap: 10 }}>
                <div className="row-gap">
                  <Users size={16} color="var(--emerald)" />
                  <strong style={{ fontSize: 14 }}>Kelola Akses Tim (SPG / SPV / Gudang)</strong>
                </div>
                <div className="grid-2">
                  <div className="field-group">
                    <label className="field-label">Email Akun Google</label>
                    <input
                      type="email"
                      className="input"
                      value={inviteEmail}
                      onChange={(e) => setInviteEmail(e.target.value)}
                      placeholder="contoh@gmail.com"
                      required
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">Peran (Role)</label>
                    <select
                      className="select"
                      value={inviteRole}
                      onChange={(e) => setInviteRole(e.target.value as AccessRole)}
                    >
                      <option value="SPG">SPG (Input Jual, Terima, Mutasi & Ajukan Retur)</option>
                      <option value="SPV">SPV (Approve & Edit Retur, Config Diskon)</option>
                      <option value="GUDANG">GUDANG (Operasional Gudang & Edit Retur)</option>
                    </select>
                  </div>
                </div>

                {inviteRole !== "GUDANG" && (
                  <div className="field-group">
                    <label className="field-label">
                      Batasi Toko Tertentu (kosong = akses semua toko; terpilih {inviteStores.length})
                    </label>
                    <div className="store-checklist" style={{ maxHeight: 150 }}>
                      {stores
                        .filter((s) => s.active)
                        .map((s) => {
                          const checked = inviteStores.includes(s.id);
                          return (
                            <div
                              key={s.id}
                              role="button"
                              tabIndex={0}
                              className={`store-check-item ${checked ? "checked" : ""}`}
                              onClick={() =>
                                setInviteStores((prev) =>
                                  prev.includes(s.id)
                                    ? prev.filter((x) => x !== s.id)
                                    : [...prev, s.id]
                                )
                              }
                            >
                              {checked ? (
                                <CheckSquare size={15} color="var(--emerald)" />
                              ) : (
                                <Square size={15} />
                              )}
                              <span style={{ fontSize: 12 }}>{s.name}</span>
                            </div>
                          );
                        })}
                    </div>
                  </div>
                )}

                <div style={{ display: "flex", justifyContent: "flex-end" }}>
                  <button type="submit" className="btn btn-sm btn-primary" disabled={busy}>
                    <Plus size={14} />
                    Simpan Akses Anggota
                  </button>
                </div>

                {(profile?.spgEmails.length ?? 0) > 0 && (
                  <div className="table-wrap">
                    <table className="data-table">
                      <thead>
                        <tr>
                          <th>Email Terdaftar</th>
                          <th>Role</th>
                          <th>Toko Ditugaskan</th>
                          <th className="r">Aksi</th>
                        </tr>
                      </thead>
                      <tbody>
                        {profile?.spgEmails.map((em) => {
                          const key = em.toLowerCase();
                          const r = profile.spgRoleIdsMap[key] ?? "SPG";
                          const stIds = profile.spgStoreIdsMap[key] ?? [];
                          return (
                            <tr key={key}>
                              <td>{em}</td>
                              <td>
                                <span className="badge badge-indigo">{r}</span>
                              </td>
                              <td style={{ fontSize: 12 }}>
                                {stIds.length === 0 ? "Semua Toko" : stIds.join(", ")}
                              </td>
                              <td className="r">
                                <button
                                  type="button"
                                  className="btn btn-sm btn-soft-danger"
                                  onClick={() => handleRemoveInvite(em)}
                                  disabled={busy}
                                >
                                  <Trash2 size={13} />
                                </button>
                              </td>
                            </tr>
                          );
                        })}
                      </tbody>
                    </table>
                  </div>
                )}
              </form>
            </>
          )}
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
