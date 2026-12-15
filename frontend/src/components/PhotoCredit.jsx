// Namensnennung für Creative-Commons-Fotos (Openverse): Fotograf → Quelle, Lizenz → Lizenztext.
// Ältere Bilder ohne Lizenzangabe stammen von Pixabay.
import { useTranslation } from 'react-i18next';

export default function PhotoCredit({ image }) {
  const { t } = useTranslation('nutrition');
  if (!image) return null;
  const author = image.sourceUrl
    ? <a href={image.sourceUrl} target="_blank" rel="noreferrer">{image.photographer || t('credit.unknown')}</a>
    : (image.photographer || t('credit.unknown'));
  if (!image.license) {
    return <>{t('credit.by')} {author} {t('credit.on')} <a href="https://pixabay.com" target="_blank" rel="noreferrer">Pixabay</a></>;
  }
  return (
    <>
      {t('credit.photo')} {author},{' '}
      {image.licenseUrl
        ? <a href={image.licenseUrl} target="_blank" rel="noreferrer">{image.license}</a>
        : image.license}
      {' '}{t('credit.via')} <a href="https://openverse.org" target="_blank" rel="noreferrer">Openverse</a>
    </>
  );
}
