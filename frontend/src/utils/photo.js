// Verkleinert ein Foto im Browser auf höchstens 1024 px (JPEG). Spart Upload-Zeit und KI-Kontingent.
export async function shrinkPhoto(file, max = 1024, quality = 0.82) {
  try {
    const bitmap = await createImageBitmap(file);
    const scale = Math.min(1, max / Math.max(bitmap.width, bitmap.height));
    const canvas = document.createElement('canvas');
    canvas.width = Math.round(bitmap.width * scale);
    canvas.height = Math.round(bitmap.height * scale);
    canvas.getContext('2d').drawImage(bitmap, 0, 0, canvas.width, canvas.height);
    bitmap.close?.();
    const blob = await new Promise(done => canvas.toBlob(done, 'image/jpeg', quality));
    return blob ?? file;
  } catch {
    return file; // Format, das der Browser nicht lesen kann: Original schicken, der Dienst prüft es
  }
}
