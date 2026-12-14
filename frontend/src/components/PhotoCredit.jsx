// Namensnennung für Creative-Commons-Fotos (Openverse): Fotograf → Quelle, Lizenz → Lizenztext.
// Ältere Bilder ohne Lizenzangabe stammen von Pixabay.
export default function PhotoCredit({ image }) {
  if (!image) return null;
  const author = image.sourceUrl
    ? <a href={image.sourceUrl} target="_blank" rel="noreferrer">{image.photographer || 'Unknown'}</a>
    : (image.photographer || 'Unknown');
  if (!image.license) {
    return <>Photo by {author} on <a href="https://pixabay.com" target="_blank" rel="noreferrer">Pixabay</a></>;
  }
  return (
    <>
      Photo: {author},{' '}
      {image.licenseUrl
        ? <a href={image.licenseUrl} target="_blank" rel="noreferrer">{image.license}</a>
        : image.license}
      {' '}via <a href="https://openverse.org" target="_blank" rel="noreferrer">Openverse</a>
    </>
  );
}
