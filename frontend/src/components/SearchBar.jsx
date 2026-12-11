import { Funnel, Search } from 'lucide-react';

// Große Suchleiste mit optionalem Filter-Button (Anzahl aktiver Filter als Badge)
export default function SearchBar({ value, onChange, placeholder, filterOpen, onToggleFilter, activeFilters = 0 }) {
  return (
    <div className="search-row">
      <label className="search-field">
        <Search size={20} aria-hidden="true" />
        <input type="search" value={value} placeholder={placeholder} aria-label={placeholder}
          onChange={e => onChange(e.target.value)} />
      </label>
      {onToggleFilter && (
        <button type="button" className={`filter-toggle${filterOpen ? ' is-open' : ''}`}
          onClick={onToggleFilter} aria-expanded={filterOpen} aria-label="Filter">
          <Funnel size={18} aria-hidden="true" />
          <span className="filter-label">Filter</span>
          {activeFilters > 0 && <span className="filter-badge">{activeFilters}</span>}
        </button>
      )}
    </div>
  );
}
