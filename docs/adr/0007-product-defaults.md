# ADR-0007: Product defaults (currency, audio retention, speech-to-text model)

- Status: Accepted
- Date: 2026-11-28

## Decision

- **Currency:** TRY only. Money columns are `numeric(15,2)` with no currency column; the UI always formats as TRY.
- **Audio retention:** voice recordings are deleted automatically **90 days** after upload (daily JobRunr job);
  transcripts are kept. The period is a configuration property (`app.audio-retention-days`, default 90).
- **Speech-to-text model:** the production server has 8+ vCPU / 16+ GB RAM, so use a large quantized Whisper model
  (`large-v3-turbo`, q5/q8 GGML) with language fixed to Turkish. The model file lives on a mounted volume and its path
  is configurable (`app.stt.model-path`), so a smaller model can be used in development. When the file is missing
  it is downloaded once from `app.stt.model-url` (Hugging Face, model weights only; no user data is sent).
  Development uses `ggml-base-q5_1` (`make stt-model`).
