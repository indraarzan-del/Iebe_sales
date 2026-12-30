import type { SalesChannel, StoreAddressMeta, StoreOutlet } from "../types/models";

function addressCacheKey(ownerUid: string): string {
  return `iebe_store_addresses_${ownerUid || "default"}`;
}

export function loadStoreAddressCache(ownerUid: string): Record<string, StoreAddressMeta> {
  try {
    const raw = localStorage.getItem(addressCacheKey(ownerUid));
    if (!raw) return {};
    const parsed = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object") return {};
    return parsed as Record<string, StoreAddressMeta>;
  } catch {
    return {};
  }
}

export function saveStoreAddressCacheEntry(ownerUid: string, meta: StoreAddressMeta): void {
  try {
    const current = loadStoreAddressCache(ownerUid);
    current[meta.storeId] = meta;
    localStorage.setItem(addressCacheKey(ownerUid), JSON.stringify(current));
  } catch {
    // Ignore storage quota errors
  }
}

export function removeStoreAddressCacheEntry(ownerUid: string, storeId: string): void {
  try {
    const current = loadStoreAddressCache(ownerUid);
    delete current[storeId];
    localStorage.setItem(addressCacheKey(ownerUid), JSON.stringify(current));
  } catch {
    // Ignore storage errors
  }
}

export function mergeStoresWithAddressCache(
  ownerUid: string,
  stores: StoreOutlet[]
): StoreOutlet[] {
  const cache = loadStoreAddressCache(ownerUid);
  return stores.map((store) => {
    const cached = cache[store.id];
    if (!cached) return store;
    return {
      ...store,
      storeCode: store.storeCode || cached.storeCode || "",
      address: store.address || cached.address || "",
      city: store.city || cached.city || "",
      expeditionDefault: store.expeditionDefault || cached.expeditionDefault || "",
      updatedAtMs: Math.max(store.updatedAtMs ?? 0, cached.updatedAtMs ?? 0),
    };
  });
}

export function formatStoreAddressLine(store?: Partial<StoreOutlet> | null): string {
  if (!store) return "";
  const parts = [store.address?.trim(), store.city?.trim()].filter(Boolean) as string[];
  // Avoid duplicating city if address already ends with city
  if (parts.length === 2 && parts[0].toLowerCase().includes(parts[1].toLowerCase())) {
    return parts[0];
  }
  return parts.join(", ");
}

export function resolveStoreAddressDisplay(
  storeName: string,
  store?: Partial<StoreOutlet> | null
): {
  storeName: string;
  addressLine: string;
  city: string;
  expedition: string;
  hasAddress: boolean;
} {
  const cleanName = (store?.name || storeName || "").trim() || "-";
  const city = (store?.city || "").trim();
  const rawAddr = (store?.address || "").trim();
  const expedition = (store?.expeditionDefault || "").trim();
  const addressLine = formatStoreAddressLine({ address: rawAddr, city });
  return {
    storeName: cleanName,
    addressLine,
    city,
    expedition,
    hasAddress: Boolean(rawAddr || city),
  };
}

export function buildStoreAddressMeta(params: {
  storeId: string;
  storeCode?: string;
  storeName: string;
  group: SalesChannel;
  address?: string;
  city?: string;
  expeditionDefault?: string;
}): StoreAddressMeta {
  return {
    storeId: params.storeId,
    storeCode: (params.storeCode ?? "").trim().toUpperCase().slice(0, 40),
    storeName: params.storeName.trim().slice(0, 60),
    group: params.group,
    address: (params.address ?? "").trim().slice(0, 240),
    city: (params.city ?? "").trim().slice(0, 60),
    expeditionDefault: (params.expeditionDefault ?? "").trim().slice(0, 120),
    updatedAtMs: Date.now(),
  };
}
