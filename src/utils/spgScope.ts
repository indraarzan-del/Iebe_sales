import type { StoreOutlet, UserProfile, WorkspaceSession } from "../types/models";
import { isWarehouseEntityId } from "./analytics";

export interface ResolveSpgStoresParams {
  stores: StoreOutlet[];
  session: WorkspaceSession | null;
  profile: UserProfile | null;
  userDisplayName?: string;
  /** Digunakan saat Owner membuka Preview SPG untuk melihat daftar toko milik salah satu akun SPG */
  targetSpgEmail?: string;
}

/**
 * Mengembalikan daftar toko aktif yang benar-benar ditugaskan kepada akun SPG terkait.
 * Tidak pernah mengembalikan seluruh daftar toko (mis. 78 toko) apabila penugasan kosong.
 */
export function resolveSpgAssignedStores({
  stores,
  session,
  profile,
  userDisplayName = "",
  targetSpgEmail,
}: ResolveSpgStoresParams): StoreOutlet[] {
  const retailActive = stores.filter(
    (s) => s.active && !isWarehouseEntityId(s.id, s.name)
  );
  if (!session) return [];

  const sessionEmail = (session.userEmail || "").trim().toLowerCase();
  const effectiveEmail = (targetSpgEmail || sessionEmail).trim().toLowerCase();
  if (!effectiveEmail) return [];

  const explicitIds = new Set<string>();
  const mapIds = profile?.spgStoreIdsMap?.[effectiveEmail] ?? [];
  for (const id of mapIds) {
    const clean = id.trim();
    if (clean) explicitIds.add(clean);
  }

  if (session.role === "SPG" && effectiveEmail === sessionEmail) {
    for (const id of session.assignedStoreIds) {
      const clean = id.trim();
      if (clean) explicitIds.add(clean);
    }
  }

  if (explicitIds.size > 0) {
    return retailActive.filter((s) => explicitIds.has(s.id));
  }

  const displayLower =
    session.role === "SPG" && effectiveEmail === sessionEmail
      ? userDisplayName.trim().toLowerCase()
      : "";

  return retailActive.filter((s) => {
    const contactLower = (s.contactEmail || "").trim().toLowerCase();
    if (contactLower && contactLower === effectiveEmail) return true;
    const storeSpgLower = (s.spgName || "").trim().toLowerCase();
    if (displayLower && storeSpgLower && storeSpgLower === displayLower) return true;
    return false;
  });
}

export function listConfiguredSpgEmails(profile: UserProfile | null): string[] {
  if (!profile) return [];
  const all = profile.spgEmails
    .map((e) => e.trim().toLowerCase())
    .filter(Boolean);
  return all.filter((em) => (profile.spgRoleIdsMap?.[em] ?? "SPG") === "SPG");
}
