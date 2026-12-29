const MAX_DATA_URL_LENGTH = 200000;
const JPEG_DATA_URL_REGEX = /^data:image\/jpeg;base64,[A-Za-z0-9+/=]+$/;

export function isValidJpegDataUrl(value) {
  return typeof value === "string" && value.length <= MAX_DATA_URL_LENGTH && JPEG_DATA_URL_REGEX.test(value);
}

/**
 * Compresses any browser image File into a compact JPEG data URL (<= 200 KB Base64)
 * so it uploads reliably with zero extra storage setup and renders cleanly on Android & web.
 */
export async function compressImageFileToDataUrl(file) {
  if (!file) return null;
  if (!String(file.type || "").startsWith("image/")) {
    throw new Error("Please select an image file (JPG, PNG, or WebP).");
  }
  if (file.size > 20 * 1024 * 1024) {
    throw new Error("Image is too large (max 20 MB). Choose a smaller photo.");
  }

  const bitmapUrl = URL.createObjectURL(file);
  try {
    const img = await new Promise((resolve, reject) => {
      const el = new Image();
      el.onload = () => resolve(el);
      el.onerror = () => reject(new Error("Could not read that image. Try a JPG or PNG photo."));
      el.src = bitmapUrl;
    });

    const attempts = [
      { maxDim: 640, quality: 0.72 },
      { maxDim: 520, quality: 0.62 },
      { maxDim: 420, quality: 0.52 },
      { maxDim: 320, quality: 0.45 },
    ];

    const canvas = document.createElement("canvas");
    const ctx = canvas.getContext("2d");
    if (!ctx) throw new Error("Image compression is unavailable in this browser.");

    for (const { maxDim, quality } of attempts) {
      const scale = Math.min(1, maxDim / Math.max(img.naturalWidth || 1, img.naturalHeight || 1));
      const w = Math.max(1, Math.round((img.naturalWidth || 1) * scale));
      const h = Math.max(1, Math.round((img.naturalHeight || 1) * scale));
      canvas.width = w;
      canvas.height = h;
      ctx.fillStyle = "#FFFFFF";
      ctx.fillRect(0, 0, w, h);
      ctx.drawImage(img, 0, 0, w, h);
      const dataUrl = canvas.toDataURL("image/jpeg", quality);
      if (isValidJpegDataUrl(dataUrl)) {
        return dataUrl;
      }
    }
    throw new Error("Could not compress photo below size limit. Choose a simpler image.");
  } finally {
    URL.revokeObjectURL(bitmapUrl);
  }
}
