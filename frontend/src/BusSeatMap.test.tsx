import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import BusSeatMap from './BusSeatMap';

describe('BusSeatMap', () => {
  afterEach(() => {
    cleanup();
  });

  it('sorts seats numerically in a 2+2 coach layout and toggles available seats', () => {
    const onToggleSeat = vi.fn();
    const seats = [
      { seatNumber: '10', seatType: 'SEATER', status: 'AVAILABLE' },
      { seatNumber: '2', seatType: 'SEATER', status: 'BOOKED' },
      { seatNumber: '1', seatType: 'SEATER', status: 'AVAILABLE' },
      { seatNumber: '3', seatType: 'SEATER', status: 'BLOCKED' },
      { seatNumber: '4', seatType: 'SEATER', status: 'AVAILABLE' },
    ];

    render(
      <BusSeatMap
        seats={seats}
        mode="select"
        selectedSeats={['4']}
        onToggleSeat={onToggleSeat}
      />,
    );

    expect(screen.getByText('2 + 2 Coach')).toBeInTheDocument();
    expect(screen.getByText('Driver')).toBeInTheDocument();

    const buttons = screen.getAllByRole('button');
    expect(buttons.map((button) => button.textContent)).toEqual(['1', '2', '3', '4', '10']);

    expect(screen.getByRole('button', { name: 'Seat 2 (booked)' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Seat 3 (blocked)' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Seat 4 (available)' })).toHaveAttribute('aria-pressed', 'true');

    fireEvent.click(screen.getByRole('button', { name: 'Seat 10 (available)' }));
    expect(onToggleSeat).toHaveBeenCalledWith('10');
  });

  it('splits sleeper coaches into lower and upper decks with status counts in readonly mode', () => {
    const seats = Array.from({ length: 24 }, (_, idx) => ({
      seatNumber: String(idx + 1),
      seatType: 'SLEEPER',
      status: idx === 0 ? 'BOOKED' : idx === 1 ? 'BLOCKED' : 'AVAILABLE',
    }));

    render(<BusSeatMap seats={seats} mode="readonly" />);

    expect(screen.getByText('Lower deck')).toBeInTheDocument();
    expect(screen.getByText('Upper deck')).toBeInTheDocument();
    expect(screen.getByText('Available (22)')).toBeInTheDocument();
    expect(screen.getByText('Held (1)')).toBeInTheDocument();
    expect(screen.getByText('Booked (1)')).toBeInTheDocument();
  });
});
