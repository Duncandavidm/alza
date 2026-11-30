"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import type { DecodeHintType as HintType, LuminanceSource } from "@zxing/library";

// Escaner de QR de "MonAvi Caja" con la camara trasera.
// En cada vuelta (~cada 80 ms) se copia el centro del video (donde esta el
// recuadro) a un canvas de hasta 960 px y se busca el QR ahi: es mas rapido
// y lee mejor que procesar el cuadro completo en Full HD. Cada 4 vueltas se
// revisa el cuadro completo (QR fuera del recuadro). Se alternan dos
// binarizadores de zxing (ayudan con el reflejo de la pantalla del telefono y
// con luz fuerte) y, si el navegador trae BarcodeDetector (Chrome Android),
// se usa primero. La camara se apaga (todas las pistas) al cancelar, al
// desmontar o al leer un codigo valido. No se piden restricciones de enfoque
// (focusMode): rompen la camara en algunos Android.

const CODE_RE = /^[A-Z0-9]{6}$/;
const DETECTED_DELAY_MS = 450;
const SCAN_INTERVAL_MS = 80;
const MAX_SCAN_SIDE = 960;

type Detector = { detect: (source: CanvasImageSource) => Promise<{ rawValue?: string }[]> };
type DetectorCtor = {
  new (options: { formats: string[] }): Detector;
  getSupportedFormats?: () => Promise<string[]>;
};

/// "https://monavi.maday.app/canjear?code=ABC123" o "ABC123" -> "ABC123".
export function extractRedeemCode(text: string): string | null {
  const raw = (text ?? "").trim();
  if (!raw) return null;
  let candidate = raw;
  if (/^https?:\/\//i.test(raw)) {
    try {
      candidate = new URL(raw).searchParams.get("code") ?? "";
    } catch {
      return null;
    }
  }
  const code = candidate.trim().toUpperCase();
  return CODE_RE.test(code) ? code : null;
}

type TorchCapabilities = MediaTrackCapabilities & { torch?: boolean };

function stopVideoTracks(video: HTMLVideoElement | null) {
  const stream = video?.srcObject;
  if (stream && typeof (stream as MediaStream).getTracks === "function") {
    (stream as MediaStream).getTracks().forEach((track) => track.stop());
  }
  if (video) video.srcObject = null;
}

type Props = {
  onCode: (code: string) => void;
  onCancel: () => void;
  onCameraError: (message: string) => void;
};

export default function Scanner({ onCode, onCancel, onCameraError }: Props) {
  const [video, setVideo] = useState<HTMLVideoElement | null>(null);
  const [starting, setStarting] = useState(true);
  const [detected, setDetected] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [torchTrack, setTorchTrack] = useState<MediaStreamTrack | null>(null);
  const [torchOn, setTorchOn] = useState(false);

  const onCodeRef = useRef(onCode);
  const onErrorRef = useRef(onCameraError);
  useEffect(() => {
    onCodeRef.current = onCode;
    onErrorRef.current = onCameraError;
  });

  const videoRef = useCallback((node: HTMLVideoElement | null) => setVideo(node), []);

  useEffect(() => {
    if (!video) return;
    const videoEl = video;
    let cancelled = false;
    let found = false;
    let stream: MediaStream | null = null;
    let loopTimer: ReturnType<typeof setTimeout> | null = null;
    let noticeTimer: ReturnType<typeof setTimeout> | null = null;
    let doneTimer: ReturnType<typeof setTimeout> | null = null;

    const stopAll = () => {
      if (loopTimer) clearTimeout(loopTimer);
      loopTimer = null;
      stream?.getTracks().forEach((track) => track.stop());
      stream = null;
      stopVideoTracks(videoEl);
    };

    function handleText(text: string) {
      if (found || cancelled) return;
      const code = extractRedeemCode(text);
      if (!code) {
        setNotice("Ese QR no es de MonAvi. Apunta al QR del cliente.");
        if (noticeTimer) clearTimeout(noticeTimer);
        noticeTimer = setTimeout(() => setNotice(null), 2200);
        return;
      }
      found = true;
      setNotice(null);
      setDetected(true);
      try {
        navigator.vibrate?.(80);
      } catch {
        // sin vibracion
      }
      stopAll();
      doneTimer = setTimeout(() => onCodeRef.current(code), DETECTED_DELAY_MS);
    }

    async function start() {
      if (!navigator.mediaDevices?.getUserMedia) {
        onErrorRef.current("No pudimos acceder a la cámara. Revisa los permisos del navegador.");
        return;
      }
      try {
        const [lib, { HTMLCanvasElementLuminanceSource }] = await Promise.all([
          import("@zxing/library"),
          import("@zxing/browser"),
        ]);
        if (cancelled) return;

        stream = await navigator.mediaDevices.getUserMedia({
          audio: false,
          video: {
            facingMode: { ideal: "environment" },
            width: { ideal: 1920 },
            height: { ideal: 1080 },
            frameRate: { ideal: 30 },
          },
        });
        if (cancelled) {
          stopAll();
          return;
        }
        videoEl.srcObject = stream;
        await videoEl.play().catch(() => undefined);
        if (cancelled) {
          stopAll();
          return;
        }
        setStarting(false);

        // Linterna: solo si la pista la ofrece.
        const track = stream.getVideoTracks()[0] ?? null;
        if (track && typeof track.getCapabilities === "function") {
          const caps = track.getCapabilities() as TorchCapabilities;
          if (caps.torch) setTorchTrack(track);
        }

        // Lector nativo del navegador, si existe y sabe leer QR.
        let detector: Detector | null = null;
        const Native = (window as unknown as { BarcodeDetector?: DetectorCtor }).BarcodeDetector;
        if (Native) {
          try {
            const formats = (await Native.getSupportedFormats?.()) ?? ["qr_code"];
            if (formats.includes("qr_code")) detector = new Native({ formats: ["qr_code"] });
          } catch {
            detector = null;
          }
        }

        const hints = new Map<HintType, unknown>();
        hints.set(lib.DecodeHintType.POSSIBLE_FORMATS, [lib.BarcodeFormat.QR_CODE]);
        hints.set(lib.DecodeHintType.TRY_HARDER, true);
        const reader = new lib.QRCodeReader();
        const canvas = document.createElement("canvas");
        const ctx = canvas.getContext("2d", { willReadFrequently: true });
        if (!ctx) throw new Error("sin canvas");
        let frame = 0;

        const decodeWith = (source: LuminanceSource, hybrid: boolean) => {
          try {
            const binarizer = hybrid ? new lib.HybridBinarizer(source) : new lib.GlobalHistogramBinarizer(source);
            return reader.decode(new lib.BinaryBitmap(binarizer), hints).getText();
          } catch {
            return null;
          }
        };

        const scanFrame = async (): Promise<string | null> => {
          const vw = videoEl.videoWidth;
          const vh = videoEl.videoHeight;
          if (!vw || !vh || videoEl.readyState < 2) return null;
          frame += 1;
          // Centro (donde esta el recuadro) y, cada 4 vueltas, el cuadro completo.
          const full = frame % 4 === 0;
          const side = Math.min(vw, vh) * 0.85;
          const sw = full ? vw : side;
          const sh = full ? vh : side;
          const sx = (vw - sw) / 2;
          const sy = (vh - sh) / 2;
          const scale = Math.min(1, MAX_SCAN_SIDE / Math.max(sw, sh));
          canvas.width = Math.max(1, Math.round(sw * scale));
          canvas.height = Math.max(1, Math.round(sh * scale));
          ctx.drawImage(videoEl, sx, sy, sw, sh, 0, 0, canvas.width, canvas.height);

          if (detector) {
            try {
              const codes = await detector.detect(canvas);
              const raw = codes.find((c) => c.rawValue)?.rawValue;
              if (raw) return raw;
            } catch {
              detector = null;
            }
            // Con lector nativo, zxing solo en vueltas alternas.
            if (frame % 2 === 0) return null;
          }

          const source = new HTMLCanvasElementLuminanceSource(canvas);
          const text = decodeWith(source, frame % 2 === 1);
          if (text) return text;
          // De vez en cuando, imagen invertida (QR claro sobre fondo oscuro).
          if (frame % 6 === 3) return decodeWith(source.invert(), true);
          return null;
        };

        const tick = async () => {
          if (cancelled || found) return;
          try {
            const text = await scanFrame();
            if (text) handleText(text);
          } catch {
            // vuelta fallida: se intenta en la siguiente
          }
          if (!cancelled && !found) loopTimer = setTimeout(tick, SCAN_INTERVAL_MS);
        };
        void tick();
      } catch (error) {
        console.error("escaner", error);
        if (!cancelled) {
          stopAll();
          onErrorRef.current("No pudimos acceder a la cámara. Revisa los permisos del navegador.");
        }
      }
    }

    void start();
    return () => {
      cancelled = true;
      if (noticeTimer) clearTimeout(noticeTimer);
      if (doneTimer) clearTimeout(doneTimer);
      stopAll();
    };
  }, [video]);

  async function toggleTorch() {
    if (!torchTrack) return;
    const next = !torchOn;
    try {
      await torchTrack.applyConstraints({ advanced: [{ torch: next } as MediaTrackConstraintSet] });
      setTorchOn(next);
    } catch {
      setTorchTrack(null);
    }
  }

  return (
    <div className="caja-scanner">
      <div className={`caja-viewfinder${detected ? " is-detected" : ""}`}>
        <video ref={videoRef} className="caja-video" muted playsInline autoPlay />
        <div className="caja-target" aria-hidden="true">
          <span className="caja-corner tl" />
          <span className="caja-corner tr" />
          <span className="caja-corner bl" />
          <span className="caja-corner br" />
          {!detected && <span className="caja-sweep" />}
        </div>
        {detected && <div className="caja-flash" aria-hidden="true" />}
        <div className="caja-scan-status" role="status" aria-live="polite">
          {starting ? "Abriendo la cámara…" : detected ? "¡Leído!" : notice ?? "Apunta al QR del cliente"}
        </div>
      </div>
      <div className="caja-scan-actions">
        <button type="button" className="caja-btn caja-btn-secondary" onClick={onCancel}>
          Cancelar
        </button>
        {torchTrack && (
          <button
            type="button"
            className={`caja-btn caja-btn-secondary${torchOn ? " is-on" : ""}`}
            aria-pressed={torchOn}
            onClick={toggleTorch}
          >
            {torchOn ? "Apagar linterna" : "Linterna"}
          </button>
        )}
      </div>
    </div>
  );
}
