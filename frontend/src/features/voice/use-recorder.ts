import { useCallback, useEffect, useRef, useState } from 'react'

/** Formats the browser can record, in order of preference (Chrome/Firefox: webm/opus, Safari: mp4/aac). */
const MIME_TYPES = ['audio/webm;codecs=opus', 'audio/webm', 'audio/mp4', 'audio/ogg;codecs=opus']

/** Recordings stop automatically after this long. */
export const MAX_SECONDS = 10 * 60

export type RecorderState = 'idle' | 'recording' | 'unsupported' | 'denied'

export function isRecordingSupported() {
  return typeof window !== 'undefined' && 'MediaRecorder' in window && !!navigator.mediaDevices?.getUserMedia
}

/**
 * One-tap voice recording with MediaRecorder. `stop()` resolves with the finished recording; the microphone is
 * released as soon as recording ends.
 */
export function useRecorder() {
  const [state, setState] = useState<RecorderState>(isRecordingSupported() ? 'idle' : 'unsupported')
  const [seconds, setSeconds] = useState(0)
  const recorder = useRef<MediaRecorder | null>(null)
  const chunks = useRef<Blob[]>([])
  const timer = useRef<number | null>(null)
  const done = useRef<((blob: Blob | null) => void) | null>(null)

  const cleanup = useCallback(() => {
    if (timer.current) window.clearInterval(timer.current)
    timer.current = null
    recorder.current?.stream.getTracks().forEach((t) => t.stop())
    recorder.current = null
  }, [])

  useEffect(() => cleanup, [cleanup])

  const stop = useCallback((): Promise<Blob | null> => {
    const rec = recorder.current
    if (!rec || rec.state === 'inactive') return Promise.resolve(null)
    return new Promise((resolve) => {
      done.current = resolve
      rec.stop()
    })
  }, [])

  const start = useCallback(async () => {
    if (!isRecordingSupported()) {
      setState('unsupported')
      return
    }
    let stream: MediaStream
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } })
    } catch {
      setState('denied')
      return
    }
    const mimeType = MIME_TYPES.find((t) => MediaRecorder.isTypeSupported(t))
    const rec = new MediaRecorder(stream, mimeType ? { mimeType, audioBitsPerSecond: 48_000 } : undefined)
    chunks.current = []
    rec.ondataavailable = (e) => {
      if (e.data.size > 0) chunks.current.push(e.data)
    }
    rec.onstop = () => {
      const blob = chunks.current.length ? new Blob(chunks.current, { type: rec.mimeType || mimeType || 'audio/webm' }) : null
      cleanup()
      setState('idle')
      done.current?.(blob)
      done.current = null
    }
    recorder.current = rec
    rec.start(1000)
    setSeconds(0)
    setState('recording')
    const started = Date.now()
    timer.current = window.setInterval(() => {
      const s = Math.floor((Date.now() - started) / 1000)
      setSeconds(s)
      if (s >= MAX_SECONDS) void stop()
    }, 250)
  }, [cleanup, stop])

  const cancel = useCallback(() => {
    done.current = null
    const rec = recorder.current
    if (rec && rec.state !== 'inactive') {
      rec.onstop = () => {
        cleanup()
        setState('idle')
      }
      rec.stop()
    }
  }, [cleanup])

  return { state, seconds, start, stop, cancel }
}

export function formatDuration(seconds: number) {
  const m = Math.floor(seconds / 60)
  const s = seconds % 60
  return `${m}:${String(s).padStart(2, '0')}`
}
