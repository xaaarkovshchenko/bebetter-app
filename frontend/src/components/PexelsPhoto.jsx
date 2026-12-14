import { photoCredit } from '../utils/photos.js';

// Ein Pexels-Foto mit sichtbarer Namensnennung (Fotograf + Link zu Pexels, Pflicht laut Pexels).
// size: small | medium | large (Bildgröße von Pexels)
// onPick optional: macht das Bild klickbar (Namensnennung bleibt außerhalb des Buttons)
export default function PexelsPhoto({ photo, size = 'medium', className = '', onPick }) {
  if (!photo) return null;
  const src = photo[size] || photo.medium;
  const image = (
    <img src={src} alt={photo.alt || ''} loading="lazy" decoding="async"
      width={photo.width || undefined} height={photo.height || undefined} />
  );
  return (
    <figure className={`pexels-photo ${className}`.trim()}
      style={photo.avgColor ? { '--photo-bg': photo.avgColor } : undefined}>
      {onPick
        ? <button type="button" className="photo-pick" onClick={() => onPick(photo)}
            aria-label={`Choose photo: ${photo.alt || photo.photographer || 'Pexels photo'}`}>{image}</button>
        : image}
      <figcaption>
        {photo.photographerUrl
          ? <>Photo by <a href={photo.photographerUrl} target="_blank" rel="noopener noreferrer">{photo.photographer}</a></>
          : photoCredit(photo).replace(/ on Pexels$/, '')}
        {' on '}
        <a href={photo.pexelsUrl || 'https://www.pexels.com'} target="_blank" rel="noopener noreferrer">Pexels</a>
      </figcaption>
    </figure>
  );
}
