import { describe, expect, it } from 'vitest'

import { ApiError } from '../api/client'
import { describeError, formatWait } from './errors'

describe('describeError', () => {
  it('leaves errors other than rate limits alone', () => {
    expect(describeError(new ApiError(409, 'Already tracking Gucci', 60))).toBe('Already tracking Gucci')
    expect(describeError(new Error('Could not reach the server.'))).toBe('Could not reach the server.')
  })

  it('does not repeat retry advice the server already gave', () => {
    expect(describeError(new ApiError(429, 'Limit reached, try again tomorrow'))).toBe(
      'Limit reached, try again tomorrow.',
    )
  })
})

describe('formatWait', () => {
  it('rounds up to a readable unit', () => {
    expect(formatWait(0)).toBe('1 second')
    expect(formatWait(45)).toBe('45 seconds')
    expect(formatWait(61)).toBe('2 minutes')
    expect(formatWait(3600)).toBe('1 hour')
    expect(formatWait(3601)).toBe('2 hours')
  })
})
