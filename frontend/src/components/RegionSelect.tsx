import { useRegions } from '../api/trends'

export function RegionSelect({ value, onChange }: { value: string; onChange: (region: string) => void }) {
  const regions = useRegions()
  return (
    <label className="text-sm">
      Region
      <select
        value={value}
        onChange={(e) => onChange(e.target.value)}
        className="ml-2 rounded-md border border-stone-300 bg-white px-2 py-1"
      >
        {(regions.data ?? [{ code: 'US', name: 'United States' }]).map((r) => (
          <option key={r.code} value={r.code}>
            {r.name}
          </option>
        ))}
      </select>
    </label>
  )
}
