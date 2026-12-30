import type { ArticleMaster } from "../types/models";

export const ARTICLE_PHOTO_MAX_WIDTH = 800;
export const ARTICLE_PHOTO_QUALITY = 0.75;
export const ARTICLE_PHOTO_MAX_URL_LEN = 2048;
export const ARTICLE_PHOTO_MAX_DATA_LEN = 700_000;

const SAFE_DATA_IMAGE_RE = /^data:image\/(jpeg|jpg|png|webp);base64,[A-Za-z0-9+/=]+$/i;
const SAFE_HTTP_URL_RE = /^https?:\/\/[^\s]+$/i;

export interface CompressedPhotoResult {
  dataUrl: string;
  width: number;
  height: number;
  sizeKb: number;
  mimeType: string;
}

export function isValidHttpPhotoUrl(raw: string): boolean {
  const clean = raw.trim();
  if (!clean) return false;
  if (clean.length > ARTICLE_PHOTO_MAX_URL_LEN) return false;
  if (!SAFE_HTTP_URL_RE.test(clean)) return false;
  try {
    const parsed = new URL(clean);
    return parsed.protocol === "https:" || parsed.protocol === "http:";
  } catch {
    return false;
  }
}

export function isValidPhotoDataUrl(raw: string): boolean {
  const clean = raw.trim();
  if (!clean) return false;
  if (clean.length > ARTICLE_PHOTO_MAX_DATA_LEN) return false;
  return SAFE_DATA_IMAGE_RE.test(clean);
}

export function isValidArticlePhotoSrc(raw?: string | null): boolean {
  const clean = String(raw ?? "").trim();
  if (!clean) return false;
  return isValidHttpPhotoUrl(clean) || isValidPhotoDataUrl(clean);
}

export function sanitizeArticlePhotoUrl(raw?: string | null): string {
  const clean = String(raw ?? "").trim();
  return isValidHttpPhotoUrl(clean) ? clean : "";
}

export function sanitizeArticlePhotoData(raw?: string | null): string {
  const clean = String(raw ?? "").trim();
  return isValidPhotoDataUrl(clean) ? clean : "";
}

export function resolveArticlePhoto(
  article?: Pick<ArticleMaster, "photoUrl" | "photoData"> | null
): string {
  if (!article) return "";
  const url = sanitizeArticlePhotoUrl(article.photoUrl);
  if (url) return url;
  return sanitizeArticlePhotoData(article.photoData);
}

export function estimateDataUrlKb(dataUrl: string): number {
  const idx = dataUrl.indexOf(",");
  if (idx < 0) return 0;
  const base64Len = dataUrl.length - idx - 1;
  return Math.max(1, Math.round((base64Len * 3) / 4 / 1024));
}

function loadImageElement(src: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.onload = () => resolve(img);
    img.onerror = () => reject(new Error("Gagal membaca file gambar. Pilih format JPG, PNG, atau WebP."));
    img.src = src;
  });
}

function encodeCanvasImage(
  canvas: HTMLCanvasElement,
  mimeType: "image/jpeg" | "image/webp",
  quality: number
): string {
  return canvas.toDataURL(mimeType, quality);
}

/**
 * Resize and compress a user-selected photo strictly on the client:
 * - Max width 800px (preserves aspect ratio; never upscales smaller photos)
 * - Quality ~0.75 JPEG (falls back to smaller dimensions/quality if needed to stay Firestore-safe)
 */
export async function compressArticleImageFile(
  file: File,
  maxWidth = ARTICLE_PHOTO_MAX_WIDTH,
  quality = ARTICLE_PHOTO_QUALITY
): Promise<CompressedPhotoResult> {
  if (!file.type || !file.type.startsWith("image/")) {
    throw new Error("File harus berupa gambar (JPG, PNG, atau WebP).");
  }
  if (file.size > 20 * 1024 * 1024) {
    throw new Error("Ukuran file terlalu besar (maksimal 20 MB sebelum kompresi).");
  }

  const objectUrl = URL.createObjectURL(file);
  try {
    const img = await loadImageElement(objectUrl);
    const naturalW = img.naturalWidth || img.width;
    const naturalH = img.naturalHeight || img.height;
    if (!naturalW || !naturalH) {
      throw new Error("Dimensi gambar tidak valid.");
    }

    const renderPass = (targetMaxW: number, targetQ: number) => {
      const scale = naturalW > targetMaxW ? targetMaxW / naturalW : 1;
      const w = Math.max(1, Math.round(naturalW * scale));
      const h = Math.max(1, Math.round(naturalH * scale));
      const canvas = document.createElement("canvas");
      canvas.width = w;
      canvas.height = h;
      const ctx = canvas.getContext("2d");
      if (!ctx) {
        throw new Error("Browser tidak mendukung kompresi gambar (Canvas).");
      }
      // White backing ensures transparent PNGs render cleanly on JPEG output and print sheets
      ctx.fillStyle = "#FFFFFF";
      ctx.fillRect(0, 0, w, h);
      ctx.imageSmoothingEnabled = true;
      ctx.imageSmoothingQuality = "high";
      ctx.drawImage(img, 0, 0, w, h);

      const jpegUrl = encodeCanvasImage(canvas, "image/jpeg", targetQ);
      return { dataUrl: jpegUrl, width: w, height: h, mimeType: "image/jpeg" };
    };

    let result = renderPass(maxWidth, quality);
    if (result.dataUrl.length > ARTICLE_PHOTO_MAX_DATA_LEN) {
      result = renderPass(Math.min(maxWidth, 640), 0.62);
    }
    if (result.dataUrl.length > ARTICLE_PHOTO_MAX_DATA_LEN) {
      result = renderPass(Math.min(maxWidth, 520), 0.5);
    }
    if (!isValidPhotoDataUrl(result.dataUrl)) {
      throw new Error("Gambar masih terlalu besar setelah kompresi. Gunakan foto lain atau tempel URL foto.");
    }

    return {
      ...result,
      sizeKb: estimateDataUrlKb(result.dataUrl),
    };
  } finally {
    URL.revokeObjectURL(objectUrl);
  }
}
