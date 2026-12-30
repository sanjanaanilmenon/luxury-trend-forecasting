import { useCountries, useRegions } from '../api/trends'

interface Props {
  value: string
  onChange: (region: string) => void
  /** Also offer countries without data yet, which the dashboard fetches on demand. */
  allCountries?: boolean
}

export function RegionSelect({ value, onChange, allCountries = false }: Props) {
  const regions = useRegions().data ?? [{ code: 'US', name: 'United States', preset: true, hasData: true }]
  const countries = useCountries(allCountries).data ?? []

  const presets = regions.filter((r) => r.preset)
  const others = new Map(regions.filter((r) => !r.preset).map((r) => [r.code, r.name]))
  for (const country of countries) {
    if (!presets.some((p) => p.code === country.code) && !others.has(country.code)) {
      others.set(country.code, country.name)
    }
  }
  // Keep the current region selectable while the lists load, and for codes only a shared link would contain.
  if (!presets.some((p) => p.code === value) && !others.has(value)) others.set(value, value)
  const sorted = [...others].sort(([, a], [, b]) => a.localeCompare(b))

  return (
    <label className="text-sm">
      Region
      <select
        value={value}
        onChange={(e) => onChange(e.target.value)}
        className="ml-2 max-w-56 rounded-md border border-stone-300 bg-white px-2 py-1"
      >
        <optgroup label="Main regions">
          {presets.map((r) => (
            <option key={r.code} value={r.code}>
              {r.name}
            </option>
          ))}
        </optgroup>
        {sorted.length > 0 && (
          <optgroup label="Other countries">
            {sorted.map(([code, name]) => (
              <option key={code} value={code}>
                {name}
              </option>
            ))}
          </optgroup>
        )}
      </select>
    </label>
  )
}
