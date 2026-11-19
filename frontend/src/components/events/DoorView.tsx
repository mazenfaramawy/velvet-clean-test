"use client";

import { useMutation } from "@tanstack/react-query";
import { Camera, CameraOff } from "lucide-react";
import { useTranslations } from "next-intl";
import { useEffect, useRef, useState } from "react";
import { ApiError, api } from "@/lib/api";
import type { CheckInResult } from "@/lib/types";
import { Button } from "../ui/Button";

type Outcome = { ok: true; result: CheckInResult } | { ok: false; message: string };

interface Detector {
  detect: (source: CanvasImageSource) => Promise<{ rawValue: string }[]>;
}

/**
 * The door. Works three ways: a handheld scanner (types the code + Enter into the focused field),
 * typing the 8-character code, or the device camera where the browser can read QR codes.
 * The answer fills the screen: green to let in, red with the reason (BR-11) to stop.
 */
export function DoorView() {
  const t = useTranslations("door");
  const [value, setValue] = useState("");
  const [outcome, setOutcome] = useState<Outcome | null>(null);
  const [camera, setCamera] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);
  const videoRef = useRef<HTMLVideoElement>(null);
  const busy = useRef(false);
  const cameraSupported = typeof window !== "undefined" && "BarcodeDetector" in window;

  const check = useMutation({
    mutationFn: (scanned: string) => api.post<CheckInResult>("/api/passes/check-in", { scanned }),
    onSuccess: (result) => setOutcome({ ok: true, result }),
    onError: (e) => setOutcome({ ok: false, message: e instanceof ApiError ? e.message : t("failed") }),
    onSettled: () => {
      setValue("");
      busy.current = false;
      inputRef.current?.focus();
    },
  });
  const submit = (scanned: string) => {
    if (!scanned.trim() || busy.current) return;
    busy.current = true;
    check.mutate(scanned.trim());
  };

  useEffect(() => {
    if (!camera || !cameraSupported) return;
    let stream: MediaStream | null = null;
    let timer: ReturnType<typeof setInterval> | null = null;
    const Ctor = (window as unknown as { BarcodeDetector: new (o: { formats: string[] }) => Detector }).BarcodeDetector;
    const detector = new Ctor({ formats: ["qr_code"] });
    navigator.mediaDevices.getUserMedia({ video: { facingMode: "environment" } }).then((s) => {
      stream = s;
      if (videoRef.current) {
        videoRef.current.srcObject = s;
        void videoRef.current.play();
      }
      timer = setInterval(async () => {
        if (!videoRef.current || busy.current) return;
        const codes = await detector.detect(videoRef.current).catch(() => []);
        if (codes[0]) submit(codes[0].rawValue);
      }, 350);
    }).catch(() => setCamera(false));
    return () => {
      if (timer) clearInterval(timer);
      stream?.getTracks().forEach((tr) => tr.stop());
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [camera]);

  return (
    <div className="px-4 pb-12 pt-8 md:px-6">
      <h1 className="font-display text-[34px] leading-none">{t("title")}</h1>
      <p className="mt-3 text-muted">{t("intro")}</p>

      <div className="mt-8 grid gap-6 lg:grid-cols-2">
        <div>
          <form onSubmit={(e) => { e.preventDefault(); submit(value); }} className="flex gap-2">
            <label className="flex-1">
              <span className="sr-only">{t("code")}</span>
              <input ref={inputRef} autoFocus value={value} onChange={(e) => setValue(e.target.value)} placeholder={t("placeholder")}
                autoCapitalize="characters" autoComplete="off"
                className="font-display min-h-16 w-full rounded-[var(--radius-control)] border border-line-strong bg-paper px-4 text-[26px] tracking-[0.1em]" />
            </label>
            <Button type="submit" size="lg" busy={check.isPending}>{t("check")}</Button>
          </form>
          {cameraSupported ? (
            <Button variant="secondary" className="mt-3" onClick={() => setCamera((c) => !c)}>
              {camera ? <CameraOff className="size-4" aria-hidden /> : <Camera className="size-4" aria-hidden />}
              {camera ? t("stopCamera") : t("useCamera")}
            </Button>
          ) : <p className="mt-3 text-sm text-muted">{t("noCamera")}</p>}
          {camera ? <video ref={videoRef} muted playsInline className="mt-4 aspect-square w-full max-w-sm rounded-[var(--radius-sheet)] bg-ink object-cover" /> : null}
        </div>

        <div aria-live="assertive">
          {outcome ? (
            outcome.ok ? (
              <div className="rounded-[var(--radius-sheet)] bg-st-arrived px-6 py-8 text-on-status">
                <p className="text-lg">{t("welcome")}</p>
                <p className="font-display mt-1 text-[40px] leading-tight">{outcome.result.guestName}</p>
                <p className="mt-3 text-xl font-semibold">{t("admits", { count: outcome.result.admits })}</p>
                <p className="mt-1 text-on-status/85">{outcome.result.eventName}</p>
              </div>
            ) : (
              <div className="rounded-[var(--radius-sheet)] bg-st-noshow px-6 py-8 text-on-status">
                <p className="text-lg">{t("stop")}</p>
                <p className="mt-1 text-[28px] font-semibold leading-tight">{outcome.message}</p>
              </div>
            )
          ) : (
            <div className="rounded-[var(--radius-sheet)] border border-dashed border-line-strong px-6 py-10 text-center text-muted">{t("waiting")}</div>
          )}
        </div>
      </div>
    </div>
  );
}
