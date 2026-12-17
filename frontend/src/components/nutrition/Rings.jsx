// Ring für Kalorien und Makros. kind (kcal, protein, carbs, fat) bestimmt die Farbe über CSS,
// damit jedes Design seine eigenen Farben nehmen kann.
export default function Ring({ value, goal, size, stroke, kind, children, label }) {
  const r = (size - stroke) / 2;
  const c = 2 * Math.PI * r;
  const p = goal > 0 ? Math.max(0, Math.min(1, value / goal)) : 0;
  return (
    <div className={`nring nring-${kind}`} style={{ width: size, height: size }} role="img" aria-label={label}>
      <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`} aria-hidden="true">
        <circle className="nring-track" cx={size / 2} cy={size / 2} r={r} strokeWidth={stroke} />
        <circle className="nring-value" cx={size / 2} cy={size / 2} r={r} strokeWidth={stroke}
          strokeDasharray={`${c * p} ${c}`} transform={`rotate(-90 ${size / 2} ${size / 2})`} />
      </svg>
      {children && <div className="nring-center">{children}</div>}
    </div>
  );
}
