import { describe, expect, it } from 'vitest';
import {
  formatDate,
  formatDateTime,
  isIsoDateInBounds,
  tripServiceDateBounds,
} from './dates';

describe('dates helpers', () => {
  it('formats ISO dates and timestamps in dd/mm/yyyy format', () => {
    expect(formatDate('2026-12-20')).toBe('20/12/2026');
    expect(formatDate('2026-01-05')).toBe('05/01/2026');
    expect(formatDate(null, 'Never')).toBe('Never');

    const dateTime = formatDateTime('2026-07-09T10:15:00');
    expect(dateTime).toMatch(/^09\/07\/2026, /);
  });

  it('rejects absurd or invalid calendar dates outside realistic bounds', () => {
    const bounds = tripServiceDateBounds();
    expect(isIsoDateInBounds('9999-12-31', bounds.min, bounds.max)).toBe(false);
    expect(isIsoDateInBounds('0001-01-01', bounds.min, bounds.max)).toBe(false);
    expect(isIsoDateInBounds('2026-02-30', bounds.min, bounds.max)).toBe(false);
    expect(isIsoDateInBounds(bounds.max, bounds.min, bounds.max)).toBe(true);
  });
});
