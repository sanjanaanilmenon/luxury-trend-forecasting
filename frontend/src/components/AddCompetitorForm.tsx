import { useRef, useState, type FormEvent } from 'react'

import { MAX_ALIASES, MAX_NAME_LENGTH, useAddCompetitor } from '../api/competitors'
import { describeError } from '../lib/errors'
import { parseAliases } from '../lib/mentions'

export function AddCompetitorForm() {
  const [brandName, setBrandName] = useState('')
  const [aliases, setAliases] = useState('')
  const [invalid, setInvalid] = useState<string | null>(null)
  const nameInput = useRef<HTMLInputElement>(null)
  const add = useAddCompetitor()
  const error = invalid ?? (add.isError ? describeError(add.error) : null)

  function handleSubmit(event: FormEvent) {
    event.preventDefault()
    add.reset()
    const request = { brandName: brandName.trim(), aliases: parseAliases(aliases) }
    const problem = validate(request)
    setInvalid(problem)
    if (problem) return
    add.mutate(request, {
      onSuccess: () => {
        setBrandName('')
        setAliases('')
      },
      // What was typed stays, so a duplicate (409) only needs its name corrected.
      onSettled: () => nameInput.current?.focus(),
    })
  }

  return (
    <form onSubmit={handleSubmit} aria-labelledby="add-heading" className="space-y-3 rounded-lg bg-white p-4 shadow-sm">
      <h2 id="add-heading" className="font-serif text-lg">
        Add a brand
      </h2>
      <label className="block text-sm">
        Brand name
        <input
          ref={nameInput}
          required
          maxLength={MAX_NAME_LENGTH}
          autoComplete="off"
          value={brandName}
          onChange={(e) => setBrandName(e.target.value)}
          aria-describedby={error ? 'add-error' : undefined}
          className="mt-1 w-full rounded-md border border-stone-300 px-3 py-2"
        />
      </label>
      <label className="block text-sm">
        Other names (optional)
        <input
          autoComplete="off"
          value={aliases}
          onChange={(e) => setAliases(e.target.value)}
          aria-describedby="aliases-hint"
          className="mt-1 w-full rounded-md border border-stone-300 px-3 py-2"
        />
      </label>
      <p id="aliases-hint" className="text-xs text-stone-500">
        Separate names with commas, for example: LV, Vuitton. Up to {MAX_ALIASES}.
      </p>

      {error && (
        <p id="add-error" role="alert" className="text-sm text-red-700">
          {error}
        </p>
      )}
      <p role="status" className="text-sm text-stone-600">
        {add.isSuccess && `Added ${add.data.brandName}. Its mentions appear after the next daily collection.`}
      </p>

      <button
        type="submit"
        disabled={add.isPending}
        className="rounded-md bg-stone-900 px-4 py-2 text-sm text-white disabled:opacity-50"
      >
        {add.isPending ? 'Adding…' : 'Add brand'}
      </button>
    </form>
  )
}

function validate({ brandName, aliases }: { brandName: string; aliases: string[] }): string | null {
  if (!brandName) return 'Enter a brand name.'
  if (aliases.length > MAX_ALIASES) return `Enter at most ${MAX_ALIASES} other names.`
  if (aliases.some((a) => a.length > MAX_NAME_LENGTH)) return `Names can have at most ${MAX_NAME_LENGTH} characters.`
  return null
}
