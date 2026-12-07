export const IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/gif', 'image/webp']
export const IMAGE_ACCEPT = IMAGE_TYPES.join(',')
export const MAX_IMAGE_BYTES = 2 * 1024 * 1024

// Early feedback only; the server checks the file signature and size again.
export function imageFileError(file) {
  if (!file || file.size === 0) return '画像ファイルを選択してください。'
  if (!IMAGE_TYPES.includes(file.type)) return 'JPEG・PNG・GIF・WebP形式の画像を選択してください。'
  if (file.size > MAX_IMAGE_BYTES) return '画像は2MB以下にしてください。'
  return ''
}
