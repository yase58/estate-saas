/** Uploads a recording as multipart field `audio`; openapi-fetch passes FormData through unchanged. */
export function audioForm(blob: Blob): FormData {
  const form = new FormData()
  const ext = blob.type.includes('mp4') ? 'm4a' : blob.type.includes('ogg') ? 'ogg' : 'webm'
  form.append('audio', blob, `kayit.${ext}`)
  return form
}
