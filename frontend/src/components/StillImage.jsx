import { useEffect, useRef, useState } from 'react';
import { Dumbbell } from 'lucide-react';

const SIZE = 320; // Zeichenfläche (2x für scharfe Darstellung)

// Zeigt nur das erste Bild eines GIFs (spart Rechenleistung und Akku in langen Listen).
// Geladen wird erst, wenn das Bild in die Nähe des sichtbaren Bereichs kommt.
export default function StillImage({ url }) {
  const box = useRef(null);
  const canvas = useRef(null);
  const [near, setNear] = useState(false);
  const [state, setState] = useState('empty'); // empty | frame | gif

  useEffect(() => {
    if (!url) return undefined;
    const el = box.current;
    if (!el || typeof IntersectionObserver === 'undefined') { setNear(true); return undefined; }
    const observer = new IntersectionObserver(entries => {
      if (entries.some(e => e.isIntersecting)) { setNear(true); observer.disconnect(); }
    }, { rootMargin: '300px' });
    observer.observe(el);
    return () => observer.disconnect();
  }, [url]);

  useEffect(() => {
    if (!url || !near) return undefined;
    let active = true;
    const img = new Image();
    img.onload = () => {
      if (!active) return;
      try {
        const ctx = canvas.current.getContext('2d');
        const scale = Math.min(SIZE / img.naturalWidth, SIZE / img.naturalHeight);
        const w = img.naturalWidth * scale;
        const h = img.naturalHeight * scale;
        ctx.fillStyle = '#fff';
        ctx.fillRect(0, 0, SIZE, SIZE);
        ctx.drawImage(img, (SIZE - w) / 2, (SIZE - h) / 2, w, h);
        setState('frame');
      } catch {
        setState('gif');
      }
    };
    img.onerror = () => { if (active) setState('empty'); };
    img.src = url;
    return () => { active = false; img.onload = null; img.onerror = null; };
  }, [url, near]);

  return (
    <span ref={box} className="catalog-media">
      <canvas ref={canvas} width={SIZE} height={SIZE} hidden={state !== 'frame'} />
      {state === 'gif' && <img src={url} alt="" />}
      {state === 'empty' && <Dumbbell size={28} aria-hidden="true" className="icon-dumbbell" />}
    </span>
  );
}
