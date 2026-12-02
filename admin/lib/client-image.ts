/// Achica una foto en el navegador antes de subirla (logos, productos,
/// cupones). Vercel corta las peticiones de más de 4.5 MB, y las fotos del
/// teléfono suelen pasar de eso: así nunca llegan grandes al servidor.
/// Solo en el cliente (usa canvas).

const MAX_SIDE = 1600;
/// Por debajo de esto se deja tal cual.
const KEEP_UNDER_BYTES = 900 * 1024;

function loadImage(file: File): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file);
    const image = new Image();
    image.onload = () => {
      URL.revokeObjectURL(url);
      resolve(image);
    };
    image.onerror = () => {
      URL.revokeObjectURL(url);
      reject(new Error("No se pudo leer la imagen."));
    };
    image.src = url;
  });
}

function toBlob(canvas: HTMLCanvasElement, type: string, quality: number): Promise<Blob | null> {
  return new Promise((resolve) => canvas.toBlob(resolve, type, quality));
}

/// Devuelve la misma foto si ya es liviana; si no, una versión de máximo
/// 1600 px de lado. Los PNG (logos con fondo transparente) siguen en PNG; el
/// resto pasa a JPEG. Si algo falla, devuelve el archivo original.
export async function shrinkImage(file: File): Promise<File> {
  if (!file.type.startsWith("image/") || file.size <= KEEP_UNDER_BYTES) return file;
  try {
    const image = await loadImage(file);
    const scale = Math.min(1, MAX_SIDE / Math.max(image.naturalWidth, image.naturalHeight));
    const width = Math.max(1, Math.round(image.naturalWidth * scale));
    const height = Math.max(1, Math.round(image.naturalHeight * scale));
    const canvas = document.createElement("canvas");
    canvas.width = width;
    canvas.height = height;
    const context = canvas.getContext("2d");
    if (!context) return file;
    const keepPng = file.type === "image/png";
    if (!keepPng) {
      context.fillStyle = "#ffffff";
      context.fillRect(0, 0, width, height);
    }
    context.drawImage(image, 0, 0, width, height);
    const type = keepPng ? "image/png" : "image/jpeg";
    let blob = await toBlob(canvas, type, 0.85);
    // Un PNG muy pesado aún después de achicarlo: mejor JPEG.
    if (blob && keepPng && blob.size > 3 * 1024 * 1024) {
      context.globalCompositeOperation = "destination-over";
      context.fillStyle = "#ffffff";
      context.fillRect(0, 0, width, height);
      blob = await toBlob(canvas, "image/jpeg", 0.85);
    }
    if (!blob || blob.size >= file.size) return file;
    const extension = blob.type === "image/png" ? "png" : "jpg";
    const baseName = file.name.replace(/\.[^.]+$/, "") || "foto";
    return new File([blob], `${baseName}.${extension}`, { type: blob.type });
  } catch {
    return file;
  }
}

/// Achica todas las fotos de un formulario antes de enviarlo.
export async function shrinkImagesInFormData(formData: FormData): Promise<FormData> {
  const entries = Array.from(formData.entries());
  for (const [key, value] of entries) {
    if (typeof value !== "string" && value.size > 0 && value.type.startsWith("image/")) {
      const smaller = await shrinkImage(value);
      if (smaller !== value) formData.set(key, smaller, smaller.name);
    }
  }
  return formData;
}
