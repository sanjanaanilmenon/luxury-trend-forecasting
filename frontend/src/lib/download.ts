/** Saves a blob as a file through a temporary link, then releases the object URL. */
export function saveBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.append(link)
  link.click()
  link.remove()
  // Some browsers start reading the URL only after the click has returned, so revoke it a moment later.
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
