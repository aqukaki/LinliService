import { send } from './api'
export function validatePhotos(files, existing = 0) {
  if (files.length + existing > 4) throw Error('每人最多上传四张图片')
  if (files.some((f) => f.size > 5242880 || !['image/jpeg', 'image/png', 'image/webp'].includes(f.type)))
    throw Error('请选择 5 MB 以内的 JPG、PNG 或 WebP 图片')
}
export async function uploadPhotos(path, files, existing = 0) {
  validatePhotos(files, existing)
  for (let file of files) {
    if (file.type === 'image/webp') {
      const bitmap = await createImageBitmap(file)
      const canvas = document.createElement('canvas')
      const ratio = Math.min(1, 1800 / Math.max(bitmap.width, bitmap.height))
      canvas.width = bitmap.width * ratio
      canvas.height = bitmap.height * ratio
      const context = canvas.getContext('2d')
      context.fillStyle = '#fff'
      context.fillRect(0, 0, canvas.width, canvas.height)
      context.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
      bitmap.close()
      file = await new Promise((resolve) => canvas.toBlob(resolve, 'image/jpeg', 0.9))
    }
    const body = new FormData()
    body.append('file', file)
    await send(path, body)
  }
}
