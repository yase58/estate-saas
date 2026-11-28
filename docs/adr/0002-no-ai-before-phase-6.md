# ADR-0002: No AI / LLM before Phase 6; local speech-to-text only

- Status: Accepted
- Date: 2026-11-28

## Context

The original concept used an LLM to turn voice notes into structured CRM updates. That adds per-call cost, an
external dependency, privacy (KVKK) risk and non-deterministic behaviour. Most of the value can be delivered with
forms and rules.

## Decision

- **Phases 1–5 contain no LLM.** Structured fields (temperature, heat score, budget, project, follow-up date) are
  entered through forms. Matching, scoring and alerts are rule-based and explainable.
- **Voice notes** are transcribed by **whisper.cpp on the backend host**: the backend image contains the
  `whisper-cli` binary (built from source in `backend/Dockerfile`) and `ffmpeg`; a JobRunr job converts the
  recording to 16 kHz WAV and runs `whisper-cli` as a child process (model file on a mounted volume). Audio and text
  never leave the server. The transcript is appended to the customer's interaction history and description with
  date and source labels; the agent can correct it (the machine transcript is kept as `original_body`).
  - *Amended 2026-11-28 (#4):* originally "in-process via JNI". A child process was chosen instead so that a native
    crash or the model's ~1–2 GB working memory never affects the JVM, a hung run can be killed on timeout, and no
    native library has to match the JDK. Concurrency is capped (`app.stt.max-concurrent`, default 1).
- **Phase 6** adds an optional, per-tenant toggle "AI add-on" (issues #20–#24). AI output is always a suggestion that
  the user accepts; it is stored separately from user-written text.

## Consequences

- The backend needs enough CPU/RAM for the chosen Whisper model (to be sized on the Coolify host). Transcription runs
  as a JobRunr job, so the UI shows "transcribing…" and refreshes when done.
- No AI client libraries or API keys are added to the project before Phase 6.
