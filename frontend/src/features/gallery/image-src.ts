export type GalleryImage = { id: string; url: string; contentType: string }

/** Image URLs in responses are relative to the API root. */
export function imageSrc(image: { url: string }): string {
  return `/api${image.url}`
}
