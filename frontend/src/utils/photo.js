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

// Kleines Vorschaubild fürs Tagebuch (data:-URL, JPEG, höchstens 40 KB). Nur dieses bleibt gespeichert,
// das eigentliche Foto nicht. Gibt '' zurück, wenn der Browser das Bild nicht lesen kann.
export async function thumbnail(file, max = 200) {
  try {
    const bitmap = await createImageBitmap(file);
    const scale = Math.min(1, max / Math.max(bitmap.width, bitmap.height));
    const canvas = document.createElement('canvas');
    canvas.width = Math.round(bitmap.width * scale);
    canvas.height = Math.round(bitmap.height * scale);
    canvas.getContext('2d').drawImage(bitmap, 0, 0, canvas.width, canvas.height);
    bitmap.close?.();
    for (const quality of [0.75, 0.55, 0.35]) {
      const url = canvas.toDataURL('image/jpeg', quality);
      if (url.length < 50000) return url; // Base64 von ~37 KB
    }
    return '';
  } catch {
    return '';
  }
}

// Avatar: mittiger quadratischer Ausschnitt, 256 × 256 px, JPEG (data:-URL, höchstens ~110 KB).
// Gibt '' zurück, wenn der Browser das Bild nicht lesen kann.
export async function avatarImage(file, size = 256) {
  try {
    const bitmap = await createImageBitmap(file);
    const side = Math.min(bitmap.width, bitmap.height);
    const canvas = document.createElement('canvas');
    canvas.width = size;
    canvas.height = size;
    canvas.getContext('2d').drawImage(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2,
      side, side, 0, 0, size, size);
    bitmap.close?.();
    for (const quality of [0.85, 0.7, 0.5]) {
      const url = canvas.toDataURL('image/jpeg', quality);
      if (url.length < 150000) return url;
    }
    return '';
  } catch {
    return '';
  }
}

// Fortschrittsfoto: großes Bild (höchstens 1080 px, < ~430 KB) und kleine Vorschau fürs Album (< ~55 KB).
// Gibt null zurück, wenn der Browser das Bild nicht lesen kann.
export async function progressPhoto(file) {
  try {
    const bitmap = await createImageBitmap(file);
    const draw = (max, limit) => {
      const scale = Math.min(1, max / Math.max(bitmap.width, bitmap.height));
      const canvas = document.createElement('canvas');
      canvas.width = Math.round(bitmap.width * scale);
      canvas.height = Math.round(bitmap.height * scale);
      canvas.getContext('2d').drawImage(bitmap, 0, 0, canvas.width, canvas.height);
      for (const quality of [0.82, 0.7, 0.55, 0.4]) {
        const url = canvas.toDataURL('image/jpeg', quality);
        if (url.length < limit) return url;
      }
      return '';
    };
    const image = draw(1080, 580000);
    const thumbnail = draw(360, 75000);
    bitmap.close?.();
    return image && thumbnail ? { image, thumbnail } : null;
  } catch {
    return null;
  }
}

// Bild speichern: auf dem Handy über das Teilen-Menü („Bild sichern“), sonst als Datei-Download
export async function saveImage(url, name) {
  const touch = typeof window.matchMedia === 'function' && window.matchMedia('(pointer: coarse)').matches;
  if (touch && navigator.canShare) {
    try {
      const blob = await (await fetch(url)).blob();
      const file = new File([blob], name, { type: blob.type || 'image/jpeg' });
      if (navigator.canShare({ files: [file] })) {
        await navigator.share({ files: [file] });
        return;
      }
    } catch (e) {
      if (e?.name === 'AbortError') return;   // Nutzer hat das Teilen-Menü geschlossen
    }
  }
  // Bilder des Ernährungsdienstes liegen auf Heroku unter einer anderen Adresse; dort ignoriert der Browser
  // "download" und öffnet das Bild statt der App. Deshalb erst laden und als eigene Blob-Adresse speichern.
  let href = url;
  let blobUrl = null;
  if (!url.startsWith('data:')) {
    try {
      const response = await fetch(url);
      if (response.ok) href = blobUrl = URL.createObjectURL(await response.blob());
    } catch {
      // dann eben die Adresse selbst
    }
  }
  const a = document.createElement('a');
  a.href = href;
  a.download = name;
  document.body.appendChild(a);
  a.click();
  a.remove();
  if (blobUrl) setTimeout(() => URL.revokeObjectURL(blobUrl), 1000);
}

export const fileSlug = text => (text || 'meal').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '').slice(0, 40) || 'meal';
