import { Camera, CameraOff, RotateCcw, ScanBarcode, SwitchCamera } from "lucide-react";
import { useCallback, useEffect, useRef, useState } from "react";
import { normalizeScannedSku, openSkuCameraScanner } from "../utils/openSkuCameraScanner";

interface BarcodeScannerBarProps {
  onScan: (rawCode: string) => void;
  onUndo?: () => void;
  canUndo?: boolean;
  lastScanLabel?: string;
  placeholder?: string;
  compact?: boolean;
  focusSignal?: number;
  useCentralModal?: boolean;
  onError?: (message: string) => void;
}

type FacingMode = "environment" | "user";

type NativeBarcodeDetectorCtor = new (opts?: { formats?: string[] }) => {
  detect: (source: HTMLVideoElement) => Promise<Array<{ rawValue?: string }>>;
};

const COOLDOWN_MS = 950;

export function BarcodeScannerBar({
  onScan,
  onUndo,
  canUndo = false,
  lastScanLabel = "",
  placeholder = "Scan USB/Bluetooth HID lalu Enter (mis. A1BP8006WHTM)...",
  compact = false,
  focusSignal = 0,
  useCentralModal = false,
  onError,
}: BarcodeScannerBarProps) {
  const [hidValue, setHidValue] = useState("");
  const [cameraOpen, setCameraOpen] = useState(false);
  const [facingMode, setFacingMode] = useState<FacingMode>("environment");
  const [cameraStatus, setCameraStatus] = useState("");
  const [cameraEngine, setCameraEngine] = useState<"NONE" | "NATIVE" | "FALLBACK">("NONE");
  const [flashMsg, setFlashMsg] = useState("");

  const lastCodeRef = useRef<{ code: string; at: number }>({ code: "", at: 0 });
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const rafRef = useRef<number | null>(null);
  const html5ScannerRef = useRef<{ stop: () => Promise<void>; clear: () => void } | null>(null);
  const readerIdRef = useRef(`iebe_qr_reader_${Math.random().toString(36).slice(2, 8)}`);
  const hidInputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    if (focusSignal > 0 && hidInputRef.current) {
      hidInputRef.current.focus();
    }
  }, [focusSignal]);

  const emitScan = useCallback(
    (raw: string) => {
      const clean = normalizeScannedSku(raw);
      if (!clean) return;
      const now = Date.now();
      if (lastCodeRef.current.code === clean && now - lastCodeRef.current.at < COOLDOWN_MS) {
        setFlashMsg(`Anti-double-scan: ${clean} diabaikan`);
        return;
      }
      lastCodeRef.current = { code: clean, at: now };
      setFlashMsg(`Terbaca: ${clean}`);
      onScan(clean);
    },
    [onScan]
  );

  const releaseTracks = useCallback(async () => {
    if (rafRef.current !== null) {
      cancelAnimationFrame(rafRef.current);
      rafRef.current = null;
    }
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((t) => t.stop());
      streamRef.current = null;
    }
    if (videoRef.current) {
      videoRef.current.srcObject = null;
    }
    if (html5ScannerRef.current) {
      const inst = html5ScannerRef.current;
      html5ScannerRef.current = null;
      try {
        await inst.stop();
      } catch {
        // Ignore stop errors if already stopped
      }
      try {
        inst.clear();
      } catch {
        // Ignore clear errors
      }
    }
  }, []);

  const stopCamera = useCallback(async () => {
    await releaseTracks();
    setCameraOpen(false);
    setCameraEngine("NONE");
    setCameraStatus("");
  }, [releaseTracks]);

  useEffect(() => {
    return () => {
      void releaseTracks();
    };
  }, [releaseTracks]);

  const startCamera = useCallback(
    async (mode: FacingMode) => {
      await releaseTracks();
      setCameraOpen(true);
      setCameraStatus("Membuka kamera...");
      const nativeCtor = (window as unknown as { BarcodeDetector?: NativeBarcodeDetectorCtor })
        .BarcodeDetector;

      // 1) Prefer native BarcodeDetector when available
      if (nativeCtor && navigator.mediaDevices?.getUserMedia) {
        try {
          const stream = await navigator.mediaDevices.getUserMedia({
            video: {
              facingMode: { ideal: mode },
              width: { ideal: 720 },
              height: { ideal: 720 },
            },
            audio: false,
          });
          streamRef.current = stream;
          if (videoRef.current) {
            videoRef.current.srcObject = stream;
            await videoRef.current.play();
          }
          const detector = new nativeCtor({
            formats: ["code_128", "code_39", "ean_13", "ean_8", "qr_code", "upc_a"],
          });
          setCameraEngine("NATIVE");
          setCameraStatus(mode === "user" ? "Kamera depan aktif" : "Kamera aktif");

          const tick = async () => {
            if (!videoRef.current || !streamRef.current) return;
            try {
              const found = await detector.detect(videoRef.current);
              if (found.length > 0 && found[0].rawValue) {
                emitScan(found[0].rawValue);
              }
            } catch {
              // Keep scanning smoothly
            }
            rafRef.current = requestAnimationFrame(() => {
              void tick();
            });
          };
          rafRef.current = requestAnimationFrame(() => {
            void tick();
          });
          return;
        } catch {
          await releaseTracks();
        }
      }

      // 2) Fallback JS scanner via lazy-loaded html5-qrcode
      try {
        setCameraEngine("FALLBACK");
        setCameraStatus("Memuat scanner JS...");
        const mod = await import("html5-qrcode");
        const scanner = new mod.Html5Qrcode(readerIdRef.current);
        html5ScannerRef.current = scanner as unknown as {
          stop: () => Promise<void>;
          clear: () => void;
        };
        await scanner.start(
          { facingMode: mode },
          { fps: 10, aspectRatio: 1.0, qrbox: { width: 196, height: 196 } },
          (decodedText) => {
            emitScan(decodedText);
          },
          () => {
            // Ignore per-frame decode misses
          }
        );
        setCameraStatus(mode === "user" ? "Kamera depan (JS)" : "Kamera aktif (JS)");
      } catch (err) {
        setCameraStatus(
          err instanceof Error
            ? "Kamera gagal dibuka"
            : "Kamera tidak tersedia"
        );
      }
    },
    [emitScan, releaseTracks]
  );

  const handleSwitchCamera = () => {
    const nextMode: FacingMode = facingMode === "environment" ? "user" : "environment";
    setFacingMode(nextMode);
    if (cameraOpen) {
      void startCamera(nextMode);
    }
  };

  const handleOpenCameraClick = () => {
    if (useCentralModal) {
      openSkuCameraScanner({
        title: "Scan Kamera Barcode / QR",
        targetInput: hidInputRef.current,
        autoEnter: true,
        onDetected: (sku) => {
          setFlashMsg(`Terbaca: ${sku}`);
        },
        onError: (msg) => {
          setFlashMsg(msg);
          onError?.(msg);
        },
      });
      return;
    }
    void startCamera(facingMode);
  };

  const handleHidKeyDown = (e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === "Enter") {
      e.preventDefault();
      const raw = e.currentTarget.value || hidValue;
      if (raw.trim()) {
        emitScan(raw);
        setHidValue("");
      }
    }
  };

  return (
    <div
      className="card-tint"
      style={{
        display: "flex",
        flexDirection: "column",
        gap: 8,
        padding: compact ? 10 : 12,
      }}
    >
      {/* Compact Square Centered QR Camera Preview */}
      {cameraOpen && (
        <div className="qr-scanner-wrap">
          <div className="qr-scanner-frame" aria-label="Area scan kotak QR">
            <video
              ref={videoRef}
              playsInline
              muted
              className="qr-scanner-video"
              style={{
                display: cameraEngine === "NATIVE" ? "block" : "none",
              }}
            />
            <div
              id={readerIdRef.current}
              className="qr-reader-host"
              style={{
                display: cameraEngine === "FALLBACK" ? "block" : "none",
              }}
            />
            <div className="qr-corner-overlay" aria-hidden="true">
              <span className="qr-corner tl" />
              <span className="qr-corner tr" />
              <span className="qr-corner bl" />
              <span className="qr-corner br" />
              <span className="qr-scan-line" />
            </div>
            {cameraStatus && <div className="qr-status-pill">{cameraStatus}</div>}
          </div>

          <div className="row-gap" style={{ gap: 6, justifyContent: "center" }}>
            <button
              type="button"
              className="btn btn-sm"
              style={{ minHeight: 36 }}
              onClick={handleSwitchCamera}
            >
              <SwitchCamera size={14} />
              Ganti Kamera
            </button>
            <button
              type="button"
              className="btn btn-sm btn-soft-danger"
              style={{ minHeight: 36 }}
              onClick={() => void stopCamera()}
            >
              <CameraOff size={14} />
              Tutup
            </button>
          </div>
        </div>
      )}

      {/* Compact Manual / USB-HID Scan Input Row (always below QR box) */}
      <div className="row-between scanner-input-row" style={{ gap: 6, flexWrap: "wrap" }}>
        <div className="row-gap scanner-input-wrap" style={{ gap: 6, flex: 1, minWidth: 0 }}>
          <ScanBarcode size={16} color="var(--emerald)" style={{ flexShrink: 0 }} />
          <input
            ref={hidInputRef}
            type="text"
            className="input scanner-text-input"
            style={{ minHeight: compact ? 36 : 40, flex: 1, minWidth: 0 }}
            value={hidValue}
            onChange={(e) => setHidValue(e.target.value)}
            onKeyDown={handleHidKeyDown}
            placeholder={placeholder}
            aria-label="Scan barcode SKU"
          />
          <button
            type="button"
            className="btn btn-sm btn-primary scanner-enter-btn"
            style={{ minHeight: compact ? 36 : 40 }}
            onClick={() => {
              if (hidValue.trim()) {
                emitScan(hidValue);
                setHidValue("");
              }
            }}
          >
            Enter
          </button>
        </div>

        <div className="row-gap scanner-action-row" style={{ gap: 6 }}>
          {!cameraOpen && (
            <button
              type="button"
              className="btn btn-sm btn-indigo scanner-cam-btn"
              style={{ minHeight: compact ? 36 : 40 }}
              onClick={handleOpenCameraClick}
            >
              <Camera size={14} />
              Scan Kamera
            </button>
          )}
          {onUndo && (
            <button
              type="button"
              className="btn btn-sm scanner-undo-btn"
              style={{ minHeight: compact ? 36 : 40 }}
              disabled={!canUndo}
              onClick={onUndo}
              title="Batalkan scan / baris terakhir"
            >
              <RotateCcw size={14} />
              Undo
            </button>
          )}
        </div>
      </div>

      {(flashMsg || lastScanLabel) && (
        <div className="row-between" style={{ fontSize: 11.5, gap: 8, flexWrap: "wrap" }}>
          <span
            style={{
              color: flashMsg.startsWith("Anti-") ? "var(--amber)" : "var(--emerald)",
              fontWeight: 600,
            }}
          >
            {flashMsg || `Terakhir: ${lastScanLabel}`}
          </span>
          {lastScanLabel && flashMsg && (
            <span className="faint">Terakhir: {lastScanLabel}</span>
          )}
        </div>
      )}
    </div>
  );
}
