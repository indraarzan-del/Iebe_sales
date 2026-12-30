export interface OpenSkuCameraScannerOptions {
  title?: string;
  targetInput?: HTMLInputElement | null;
  autoEnter?: boolean;
  onDetected: (sku: string) => void;
  onError?: (message: string) => void;
  onClose?: () => void;
}

export interface SkuCameraScannerHandle {
  close: () => Promise<void>;
}

type FacingMode = "environment" | "user";

type NativeBarcodeDetectorCtor = new (opts?: { formats?: string[] }) => {
  detect: (source: HTMLVideoElement) => Promise<Array<{ rawValue?: string }>>;
};

const SUPPORTED_FORMATS = [
  "code_128",
  "code_39",
  "ean_13",
  "ean_8",
  "qr_code",
  "data_matrix",
];

const COOLDOWN_MS = 950;
let activeScannerClose: (() => Promise<void>) | null = null;
let lastGlobalScan: { code: string; at: number } = { code: "", at: 0 };

/** Strips control chars/newlines/tabs/spaces and converts to uppercase. */
export function normalizeScannedSku(raw: string): string {
  return String(raw || "")
    .replace(/[\u0000-\u001F\u007F\r\n\t]+/g, "")
    .trim()
    .toUpperCase()
    .replace(/\s+/g, "");
}

/** React-safe input setter that clears native validation and dispatches input/change/(Enter). */
export function fillInputAndDispatch(
  input: HTMLInputElement | null | undefined,
  sku: string,
  autoEnter = false
): void {
  if (!input) return;
  const nativeSetter = Object.getOwnPropertyDescriptor(
    window.HTMLInputElement.prototype,
    "value"
  )?.set;
  if (nativeSetter) {
    nativeSetter.call(input, sku);
  } else {
    input.value = sku;
  }
  input.setCustomValidity("");
  input.dispatchEvent(new Event("input", { bubbles: true }));
  input.dispatchEvent(new Event("change", { bubbles: true }));
  if (autoEnter) {
    input.dispatchEvent(
      new KeyboardEvent("keydown", {
        key: "Enter",
        code: "Enter",
        keyCode: 13,
        which: 13,
        bubbles: true,
        cancelable: true,
      })
    );
  }
}

function describeCameraError(err: unknown): string {
  if (!err || typeof err !== "object") {
    return "Kamera tidak dapat dibuka. Gunakan input manual atau scanner USB/Bluetooth.";
  }
  const name = String((err as { name?: string }).name || "");
  const msg = String((err as { message?: string }).message || "");
  if (name === "NotAllowedError" || name === "PermissionDeniedError" || /denied|permission/i.test(msg)) {
    return "Izin kamera ditolak. Aktifkan izin kamera di pengaturan browser lalu coba lagi.";
  }
  if (name === "NotFoundError" || name === "DevicesNotFoundError" || /not found|no device/i.test(msg)) {
    return "Kamera tidak ditemukan pada perangkat ini. Gunakan input manual atau scanner USB/Bluetooth.";
  }
  if (name === "NotReadableError" || name === "TrackStartError") {
    return "Kamera sedang digunakan aplikasi lain. Tutup aplikasi tersebut lalu coba lagi.";
  }
  if (name === "OverconstrainedError") {
    return "Kamera belakang tidak tersedia. Coba ganti kamera atau gunakan input manual.";
  }
  return msg
    ? `Kamera gagal dibuka: ${msg}. Gunakan input manual atau scanner USB/Bluetooth.`
    : "Kamera tidak tersedia. Gunakan input manual atau scanner USB/Bluetooth.";
}

function isCameraSecureContext(): boolean {
  if (window.isSecureContext) return true;
  const host = window.location.hostname;
  return host === "localhost" || host === "127.0.0.1" || host === "[::1]";
}

/**
 * Opens a compact centered square QR/Barcode camera modal.
 * Prefers native BarcodeDetector, automatically falls back to lazy-loaded html5-qrcode.
 * Always stops all MediaStream tracks and clears video.srcObject on close/cancel/detect.
 */
export function openSkuCameraScanner(
  options: OpenSkuCameraScannerOptions
): SkuCameraScannerHandle {
  // Ensure only one camera modal is open at a time
  if (activeScannerClose) {
    void activeScannerClose();
  }

  let closed = false;
  let facingMode: FacingMode = "environment";
  let stream: MediaStream | null = null;
  let rafId: number | null = null;
  let html5Scanner: { stop: () => Promise<void>; clear: () => void } | null = null;

  const readerId = `iebe_central_qr_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;

  // Build compact accessible modal overlay using app CSS theme tokens
  const backdrop = document.createElement("div");
  backdrop.className = "modal-backdrop";
  backdrop.style.zIndex = "120";
  backdrop.setAttribute("role", "dialog");
  backdrop.setAttribute("aria-modal", "true");
  backdrop.setAttribute("aria-label", options.title || "Scan Kamera SKU");

  const card = document.createElement("div");
  card.className = "modal-card";
  card.style.maxWidth = "340px";
  card.style.width = "calc(100vw - 24px)";

  const header = document.createElement("div");
  header.className = "modal-header";
  header.style.padding = "12px 14px";
  const titleEl = document.createElement("strong");
  titleEl.style.fontSize = "14px";
  titleEl.textContent = options.title || "Scan Kamera SKU / Barcode";
  const xBtn = document.createElement("button");
  xBtn.type = "button";
  xBtn.className = "btn-icon";
  xBtn.setAttribute("aria-label", "Tutup scanner");
  xBtn.textContent = "×";
  xBtn.style.fontSize = "18px";
  xBtn.style.lineHeight = "1";
  header.append(titleEl, xBtn);

  const body = document.createElement("div");
  body.className = "modal-body";
  body.style.padding = "12px 14px";
  body.style.gap = "10px";
  body.style.alignItems = "center";

  const frame = document.createElement("div");
  frame.className = "qr-scanner-frame";

  const video = document.createElement("video");
  video.className = "qr-scanner-video";
  video.playsInline = true;
  video.setAttribute("playsinline", "true");
  video.muted = true;
  video.autoplay = true;
  video.style.display = "none";

  const fallbackHost = document.createElement("div");
  fallbackHost.id = readerId;
  fallbackHost.className = "qr-reader-host";
  fallbackHost.style.display = "none";

  const overlay = document.createElement("div");
  overlay.className = "qr-corner-overlay";
  overlay.setAttribute("aria-hidden", "true");
  for (const cls of ["tl", "tr", "bl", "br"]) {
    const corner = document.createElement("span");
    corner.className = `qr-corner ${cls}`;
    overlay.appendChild(corner);
  }
  const scanLine = document.createElement("span");
  scanLine.className = "qr-scan-line";
  overlay.appendChild(scanLine);

  const statusPill = document.createElement("div");
  statusPill.className = "qr-status-pill";
  statusPill.textContent = "Membuka kamera...";

  frame.append(video, fallbackHost, overlay, statusPill);

  const errorBanner = document.createElement("div");
  errorBanner.className = "banner banner-red";
  errorBanner.style.fontSize = "12px";
  errorBanner.style.width = "100%";
  errorBanner.style.display = "none";

  const controls = document.createElement("div");
  controls.className = "row-gap";
  controls.style.justifyContent = "center";
  controls.style.width = "100%";

  const switchBtn = document.createElement("button");
  switchBtn.type = "button";
  switchBtn.className = "btn btn-sm";
  switchBtn.style.minHeight = "38px";
  switchBtn.textContent = "Ganti Kamera";

  const closeBtn = document.createElement("button");
  closeBtn.type = "button";
  closeBtn.className = "btn btn-sm btn-soft-danger";
  closeBtn.style.minHeight = "38px";
  closeBtn.textContent = "Tutup / Batal";

  controls.append(switchBtn, closeBtn);
  body.append(frame, errorBanner, controls);
  card.append(header, body);
  backdrop.appendChild(card);
  document.body.appendChild(backdrop);

  const releaseTracks = async () => {
    if (rafId !== null) {
      cancelAnimationFrame(rafId);
      rafId = null;
    }
    if (stream) {
      stream.getTracks().forEach((t) => {
        try {
          t.stop();
        } catch {
          // Ignore track stop errors
        }
      });
      stream = null;
    }
    try {
      video.pause();
    } catch {
      // Ignore pause errors
    }
    video.srcObject = null;
    if (html5Scanner) {
      const inst = html5Scanner;
      html5Scanner = null;
      try {
        await inst.stop();
      } catch {
        // Ignore already-stopped errors
      }
      try {
        inst.clear();
      } catch {
        // Ignore clear errors
      }
    }
  };

  const close = async () => {
    if (closed) return;
    closed = true;
    document.removeEventListener("keydown", onEscKey);
    if (activeScannerClose === close) {
      activeScannerClose = null;
    }
    await releaseTracks();
    backdrop.remove();
    options.onClose?.();
  };

  activeScannerClose = close;

  const onEscKey = (e: KeyboardEvent) => {
    if (e.key === "Escape") {
      e.preventDefault();
      void close();
    }
  };
  document.addEventListener("keydown", onEscKey);

  backdrop.addEventListener("click", (e) => {
    if (e.target === backdrop) {
      void close();
    }
  });
  xBtn.addEventListener("click", () => void close());
  closeBtn.addEventListener("click", () => void close());

  const showError = (msg: string) => {
    statusPill.textContent = "Kamera tidak aktif";
    errorBanner.textContent = msg;
    errorBanner.style.display = "block";
    options.onError?.(msg);
  };

  const handleDetected = async (rawValue: string) => {
    if (closed) return;
    const sku = normalizeScannedSku(rawValue);
    if (!sku) return;
    const now = Date.now();
    if (lastGlobalScan.code === sku && now - lastGlobalScan.at < COOLDOWN_MS) {
      statusPill.textContent = `Anti-double-scan: ${sku}`;
      return;
    }
    lastGlobalScan = { code: sku, at: now };
    statusPill.textContent = `Terbaca: ${sku}`;

    await close();
    fillInputAndDispatch(options.targetInput, sku, Boolean(options.autoEnter));
    options.onDetected(sku);
  };

  const startStream = async (mode: FacingMode) => {
    await releaseTracks();
    if (closed) return;
    errorBanner.style.display = "none";
    statusPill.textContent = "Membuka kamera...";

    if (!isCameraSecureContext()) {
      showError(
        "Kamera memerlukan koneksi aman (HTTPS) atau localhost. Gunakan input manual / scanner fisik USB."
      );
      return;
    }

    if (!navigator.mediaDevices || typeof navigator.mediaDevices.getUserMedia !== "function") {
      showError(
        "Browser ini tidak mendukung akses kamera. Gunakan Chrome/Safari terbaru atau scanner fisik USB."
      );
      return;
    }

    const nativeCtor = (window as unknown as { BarcodeDetector?: NativeBarcodeDetectorCtor })
      .BarcodeDetector;

    // 1) Prefer native BarcodeDetector when available
    if (nativeCtor) {
      try {
        const mediaStream = await navigator.mediaDevices.getUserMedia({
          video: {
            facingMode: { ideal: mode },
            width: { ideal: 720 },
            height: { ideal: 720 },
          },
          audio: false,
        });
        if (closed) {
          mediaStream.getTracks().forEach((t) => t.stop());
          return;
        }
        stream = mediaStream;
        fallbackHost.style.display = "none";
        video.style.display = "block";
        video.srcObject = mediaStream;
        await video.play();

        const detector = new nativeCtor({ formats: SUPPORTED_FORMATS });
        statusPill.textContent =
          mode === "user" ? "Kamera depan aktif (BD)" : "Arahkan barcode/QR ke kotak";

        const tick = async () => {
          if (closed || !stream) return;
          try {
            const results = await detector.detect(video);
            if (results.length > 0 && results[0].rawValue) {
              await handleDetected(results[0].rawValue);
              return;
            }
          } catch {
            // Keep scanning smoothly
          }
          rafId = requestAnimationFrame(() => {
            void tick();
          });
        };
        rafId = requestAnimationFrame(() => {
          void tick();
        });
        return;
      } catch (nativeErr) {
        await releaseTracks();
        // If permission explicitly denied or no camera, fail fast with clear message
        const errName = String((nativeErr as { name?: string })?.name || "");
        if (
          errName === "NotAllowedError" ||
          errName === "PermissionDeniedError" ||
          errName === "NotFoundError" ||
          errName === "DevicesNotFoundError"
        ) {
          showError(describeCameraError(nativeErr));
          return;
        }
      }
    }

    // 2) Fallback JS scanner (html5-qrcode / ZXing-compatible)
    try {
      video.style.display = "none";
      fallbackHost.style.display = "block";
      statusPill.textContent = "Memuat scanner fallback JS...";
      const mod = await import("html5-qrcode");
      if (closed) return;
      const scanner = new mod.Html5Qrcode(readerId);
      html5Scanner = scanner as unknown as { stop: () => Promise<void>; clear: () => void };
      await scanner.start(
        { facingMode: mode },
        { fps: 10, aspectRatio: 1.0, qrbox: { width: 196, height: 196 } },
        (decodedText) => {
          void handleDetected(decodedText);
        },
        () => {
          // Ignore per-frame decode misses
        }
      );
      if (closed) {
        await releaseTracks();
        return;
      }
      statusPill.textContent =
        mode === "user" ? "Kamera depan aktif (JS)" : "Arahkan barcode/QR ke kotak";
    } catch (fallbackErr) {
      await releaseTracks();
      showError(describeCameraError(fallbackErr));
    }
  };

  switchBtn.addEventListener("click", () => {
    facingMode = facingMode === "environment" ? "user" : "environment";
    void startStream(facingMode);
  });

  void startStream(facingMode);
  return { close };
}
