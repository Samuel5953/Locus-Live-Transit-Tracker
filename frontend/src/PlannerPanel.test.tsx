import { render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import PlannerPanel from './PlannerPanel';
import { searchStops } from './api';

vi.mock('./api', () => ({
  searchStops: vi.fn(),
  planJourney: vi.fn(),
  fetchTripOccupancy: vi.fn(),
  fetchTripAlerts: vi.fn(),
}));

describe('PlannerPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('renders the planner and loads stops from the API', async () => {
    vi.mocked(searchStops).mockResolvedValue([
      {
        id: 'stop-a',
        code: 'AAA',
        name: 'Alpha',
        address: null,
        latitude: 0,
        longitude: 0,
      },
      {
        id: 'stop-b',
        code: 'BBB',
        name: 'Bravo',
        address: null,
        latitude: 0,
        longitude: 0,
      },
    ]);

    render(<PlannerPanel />);

    expect(screen.getByRole('heading', { name: /multi-bus journey planner/i }))
      .toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getAllByRole('option', { name: /AAA · Alpha/i })).toHaveLength(2);
    });
    expect(screen.getAllByRole('option', { name: /BBB · Bravo/i })).toHaveLength(2);
    expect(screen.getByRole('button', { name: /plan journey/i })).toBeInTheDocument();
  });
});
