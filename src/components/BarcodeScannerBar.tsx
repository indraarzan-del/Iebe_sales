import { Camera, CameraOff, RotateCcw, ScanBarcode } from "lucide-react";
import { useCallback, useEffect, useRef, useState } from "react";

interface BarcodeScannerBarProps {
  onScan: (rawCode: string) => void;
  onUndo?: () => void;
  canUndo?: boolean;
  lastScanLabel?: string;
  placeholder?: string;
  compact?: boolean;
  focusSignal?: number;
}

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
}: BarcodeScannerBarProps) {
  const [hidValue, setHidValue] = useState("");
  const [cameraOpen, setCameraOpen] = useState(false);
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
      const clean = raw.trim().toUpperCase().replace(/\s+/g, "");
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

  const stopCamera = useCallback(async () => {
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
    setCameraOpen(false);
    setCameraEngine("NONE");
    setCameraStatus("");
  }, []);

  useEffect(() => {
    return () => {
      void stopCamera();
    };
  }, [stopCamera]);

  const startCamera = async () => {
    setCameraOpen(true);
    setCameraStatus("Membuka kamera...");
    const nativeCtor = (window as unknown as { BarcodeDetector?: NativeBarcodeDetectorCtor })
      .BarcodeDetector;

    // 1) Prefer native BarcodeDetector when available
    if (nativeCtor && navigator.mediaDevices?.getUserMedia) {
      try {
        const stream = await navigator.mediaDevices.getUserMedia({
          video: { facingMode: { ideal: "environment" } },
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
        setCameraStatus("Kamera aktif (BarcodeDetector)");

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
        // Fall through to html5-qrcode JS fallback
        if (streamRef.current) {
          streamRef.current.getTracks().forEach((t) => t.stop());
          streamRef.current = null;
        }
      }
    }

    // 2) Fallback JS scanner via lazy-loaded html5-qrcode
    try {
      setCameraEngine("FALLBACK");
      setCameraStatus("Memuat scanner kamera fallback (JS)...");
      const mod = await import("html5-qrcode");
      const scanner = new mod.Html5Qrcode(readerIdRef.current);
      html5ScannerRef.current = scanner as unknown as { stop: () => Promise<void>; clear: () => void };
      await scanner.start(
        { facingMode: "environment" },
        { fps: 10, qrbox: { width: 240, height: 110 } },
        (decodedText) => {
          emitScan(decodedText);
        },
        () => {
          // Ignore per-frame decode misses
        }
      );
      setCameraStatus("Kamera aktif (Fallback JS)");
    } catch (err) {
      setCameraStatus(
        err instanceof Error
          ? `Kamera gagal dibuka: ${err.message}. Gunakan scanner USB/input manual.`
          : "Kamera tidak tersedia. Gunakan scanner USB/input manual."
      );
    }
  };

  const handleHidKeyDown = (e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === "Enter") {
      e.preventDefault();
      if (hidValue.trim()) {
        emitScan(hidValue);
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
      <div className="row-between" style={{ gap: 8, flexWrap: "wrap" }}>
        <div className="row-gap" style={{ gap: 6, flex: 1, minWidth: 220 }}>
          <ScanBarcode size={17} color="var(--emerald)" />
          <input
            ref={hidInputRef}
            type="text"
            className="input"
            style={{ minHeight: compact ? 36 : 40, flex: 1 }}
            value={hidValue}
            onChange={(e) => setHidValue(e.target.value)}
            onKeyDown={handleHidKeyDown}
            placeholder={placeholder}
            aria-label="Scan barcode SKU"
          />
          <button
            type="button"
            className="btn btn-sm btn-primary"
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

        <div className="row-gap" style={{ gap: 6 }}>
          <button
            type="button"
            className={`btn btn-sm ${cameraOpen ? "btn-soft-danger" : "btn-indigo"}`}
            onClick={() => (cameraOpen ? void stopCamera() : void startCamera())}
          >
            {cameraOpen ? <CameraOff size={14} /> : <Camera size={14} />}
            {cameraOpen ? "Tutup Kamera" : "Scan Kamera"}
          </button>
          {onUndo && (
            <button
              type="button"
              className="btn btn-sm"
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
          <span style={{ color: flashMsg.startsWith("Anti-") ? "var(--amber)" : "var(--emerald)", fontWeight: 600 }}>
            {flashMsg || `Terakhir: ${lastScanLabel}`}
          </span>
          {lastScanLabel && flashMsg && (
            <span className="faint">Terakhir: {lastScanLabel}</span>
          )}
        </div>
      )}

      {cameraOpen && (
        <div
          style={{
            borderRadius: 10,
            overflow: "hidden",
            border: "1px solid var(--border)",
            background: "#000",
            position: "relative",
          }}
        >
          <video
            ref={videoRef}
            playsInline
            muted
            style={{
              width: "100%",
              maxHeight: 220,
              objectFit: "cover",
              display: cameraEngine === "NATIVE" ? "block" : "none",
            }}
          />
          <div
            id={readerIdRef.current}
            style={{
              width: "100%",
              display: cameraEngine === "FALLBACK" ? "block" : "none",
            }}
          />
          {cameraStatus && (
            <div
              style={{
                padding: "6px 10px",
                fontSize: 11.5,
                color: "#fff",
                background: "rgba(0,0,0,0.68)",
              }}
            >
              {cameraStatus}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
