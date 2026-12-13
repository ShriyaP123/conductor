/** Turns a picture the user pasted or chose into a smaller JPEG (base64), so it is quick to send and cheap for the AI to read. */
export interface PickedImage {
  id: string;
  name: string;
  mediaType: string;
  data: string;        // base64, no "data:" prefix
  preview: string;     // object URL for the thumbnail
}

export const MAX_IMAGES = 4;
const MAX_SIDE = 1600;

export async function prepareImage(file: File): Promise<PickedImage> {
  const bitmap = await createImageBitmap(file);
  const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.round(bitmap.width * scale);
  canvas.height = Math.round(bitmap.height * scale);
  const ctx = canvas.getContext("2d");
  if (!ctx) throw new Error("Could not read that image.");
  ctx.fillStyle = "#ffffff";                       // transparent screenshots become white, not black
  ctx.fillRect(0, 0, canvas.width, canvas.height);
  ctx.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  const blob: Blob = await new Promise((resolve, reject) =>
    canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("Could not read that image."))), "image/jpeg", 0.9));
  const data = await new Promise<string>((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result).split(",")[1] ?? "");
    reader.onerror = () => reject(new Error("Could not read that image."));
    reader.readAsDataURL(blob);
  });
  return {
    id: Math.random().toString(36).slice(2),
    name: file.name && file.name !== "image.png" ? file.name : "Screenshot",
    mediaType: "image/jpeg", data, preview: URL.createObjectURL(blob),
  };
}
