async function readImage(file: File): Promise<HTMLImageElement> {
  if (!file.type.startsWith('image/')) throw new Error('请选择图片文件。')
  if (file.size > 10 * 1024 * 1024) throw new Error('图片不能超过 10 MB。')

  const url = URL.createObjectURL(file)
  const image = new Image()
  try {
    image.src = url
    await image.decode()
  } catch {
    throw new Error('无法读取这张图片。')
  } finally {
    URL.revokeObjectURL(url)
  }
  if (!image.naturalWidth || !image.naturalHeight) throw new Error('无法读取这张图片。')
  return image
}

function renderJpeg(
  image: HTMLImageElement, width: number, height: number,
  sourceWidth = image.naturalWidth, sourceHeight = image.naturalHeight,
): string {
  const canvas = document.createElement('canvas')
  canvas.width = width
  canvas.height = height
  const context = canvas.getContext('2d')
  if (!context) throw new Error('无法处理这张图片。')

  context.fillStyle = '#fff'
  context.fillRect(0, 0, width, height)
  context.drawImage(image, (image.naturalWidth - sourceWidth) / 2, (image.naturalHeight - sourceHeight) / 2,
    sourceWidth, sourceHeight, 0, 0, width, height)
  const data = canvas.toDataURL('image/jpeg', 0.85)
  if (!data.startsWith('data:image/jpeg;base64,')) throw new Error('无法生成 JPEG 图片。')
  return data
}

export async function compressAvatar(file: File, size = 256): Promise<string> {
  const image = await readImage(file)
  const side = Math.min(image.naturalWidth, image.naturalHeight)
  return renderJpeg(image, size, size, side, side)
}

export async function compressCover(file: File): Promise<string> {
  const image = await readImage(file)
  const longEdge = Math.max(image.naturalWidth, image.naturalHeight)
  // 书目列表会一并加载封面，细节密集的图片需要进一步缩小。
  for (const maxEdge of [960, 720, 540, 405, 300]) {
    const scale = Math.min(1, maxEdge / longEdge)
    const width = Math.max(1, Math.round(image.naturalWidth * scale))
    const height = Math.max(1, Math.round(image.naturalHeight * scale))
    const data = renderJpeg(image, width, height)
    if (data.length <= 300 * 1024) return data
  }
  throw new Error('封面图片过大，请选择较小的图片。')
}
