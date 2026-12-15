import { useMemo } from 'react';

export interface BusSeatItem {
  seatNumber: string;
  seatType: string;
  status: string;
}

interface BusSeatMapProps {
  seats: BusSeatItem[];
  mode?: 'select' | 'readonly';
  selectedSeats?: string[];
  onToggleSeat?: (seatNumber: string) => void;
}

function sortSeatsNumerically(seats: BusSeatItem[]): BusSeatItem[] {
  return [...seats].sort((a, b) =>
    a.seatNumber.localeCompare(b.seatNumber, undefined, { numeric: true }),
  );
}

function chunkIntoRows<T>(items: T[], size: number): T[][] {
  const rows: T[][] = [];
  for (let index = 0; index < items.length; index += size) {
    rows.push(items.slice(index, index + size));
  }
  return rows;
}

function splitSleeperDecks(seats: BusSeatItem[]): Array<{ label: string; seats: BusSeatItem[] }> {
  if (seats.length <= 18) {
    return [{ label: 'Sleeper deck', seats }];
  }
  const midpoint = Math.ceil(seats.length / 6) * 3;
  return [
    { label: 'Lower deck', seats: seats.slice(0, midpoint) },
    { label: 'Upper deck', seats: seats.slice(midpoint) },
  ];
}

function seatStateClass(seat: BusSeatItem, selected: boolean): string {
  const status = seat.status.toUpperCase();
  if (selected) {
    return 'selected';
  }
  if (status === 'AVAILABLE') {
    return 'available';
  }
  if (status === 'BLOCKED') {
    return 'blocked';
  }
  return 'booked';
}

function SteeringWheelIcon() {
  return (
    <svg
      width="16"
      height="16"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.9"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <circle cx="12" cy="12" r="9" />
      <circle cx="12" cy="12" r="2.2" />
      <path d="M3.5 10.5h6.4M14.1 10.5h6.4M12 14.2V21" />
    </svg>
  );
}

export default function BusSeatMap({
  seats,
  mode = 'readonly',
  selectedSeats = [],
  onToggleSeat,
}: BusSeatMapProps) {
  const sortedSeats = useMemo(() => sortSeatsNumerically(seats), [seats]);
  const isSleeper = sortedSeats.some((seat) => seat.seatType.toUpperCase() === 'SLEEPER');

  const decks = useMemo(() => {
    if (!isSleeper) {
      return [{ label: 'Coach deck', seats: sortedSeats }];
    }
    return splitSleeperDecks(sortedSeats);
  }, [isSleeper, sortedSeats]);

  const counts = useMemo(() => {
    let available = 0;
    let blocked = 0;
    let booked = 0;
    for (const seat of sortedSeats) {
      const status = seat.status.toUpperCase();
      if (status === 'AVAILABLE') {
        available += 1;
      } else if (status === 'BLOCKED') {
        blocked += 1;
      } else {
        booked += 1;
      }
    }
    return { available, blocked, booked };
  }, [sortedSeats]);

  if (sortedSeats.length === 0) {
    return null;
  }

  const leftCount = isSleeper ? 1 : 2;
  const rightCount = 2;
  const rowSize = leftCount + rightCount;

  function renderSeat(seat: BusSeatItem | undefined, slotKey: string) {
    if (!seat) {
      return <span key={slotKey} className="bus-seat-spacer" aria-hidden="true" />;
    }

    const available = seat.status.toUpperCase() === 'AVAILABLE';
    const selected = mode === 'select' && selectedSeats.includes(seat.seatNumber);
    const stateClass = seatStateClass(seat, selected);
    const classes = `seat bus-seat ${isSleeper ? 'sleeper' : 'seater'} ${stateClass}`;
    const label = `Seat ${seat.seatNumber} (${seat.status.toLowerCase()})`;

    if (mode === 'select') {
      return (
        <button
          key={seat.seatNumber}
          type="button"
          className={classes}
          disabled={!available}
          aria-label={label}
          aria-pressed={selected}
          title={label}
          onClick={() => onToggleSeat?.(seat.seatNumber)}
        >
          <span className="bus-seat-headrest" aria-hidden="true" />
          <span className="bus-seat-number">{seat.seatNumber}</span>
        </button>
      );
    }

    return (
      <span key={seat.seatNumber} className={classes} title={label} aria-label={label}>
        <span className="bus-seat-headrest" aria-hidden="true" />
        <span className="bus-seat-number">{seat.seatNumber}</span>
      </span>
    );
  }

  return (
    <div className="bus-seat-map" data-layout={isSleeper ? 'sleeper' : 'seater'}>
      {mode === 'readonly' && (
        <div className="seat-legend bus-seat-summary">
          <span><i className="seat-legend-dot available" /> Available ({counts.available})</span>
          <span><i className="seat-legend-dot blocked" /> Held ({counts.blocked})</span>
          <span><i className="seat-legend-dot unavailable" /> Booked ({counts.booked})</span>
        </div>
      )}

      <div className={`bus-decks ${decks.length > 1 ? 'multi-deck' : ''}`}>
        {decks.map((deck, deckIndex) => {
          const rows = chunkIntoRows(deck.seats, rowSize);
          return (
            <div key={deck.label} className="bus-cabin">
              <div className="bus-cabin-front">
                {deckIndex === 0 ? (
                  <>
                    <span className="bus-door-badge">Door</span>
                    <span className="bus-deck-title">{isSleeper ? deck.label : '2 + 2 Coach'}</span>
                    <span className="bus-driver-badge" title="Driver">
                      <SteeringWheelIcon />
                      Driver
                    </span>
                  </>
                ) : (
                  <>
                    <span className="bus-door-badge">Upper</span>
                    <span className="bus-deck-title">{deck.label}</span>
                    <span className="bus-driver-badge">1 + 2</span>
                  </>
                )}
              </div>

              <div className="bus-cabin-rows">
                {rows.map((row, rowIndex) => (
                  <div
                    key={`${deck.label}-row-${rowIndex}`}
                    className={`bus-seat-row ${isSleeper ? 'sleeper-row' : 'seater-row'}`}
                  >
                    <div className="bus-seat-bank">
                      {Array.from({ length: leftCount }, (_, colIndex) =>
                        renderSeat(row[colIndex], `${deck.label}-${rowIndex}-l-${colIndex}`),
                      )}
                    </div>
                    <div className="bus-aisle" aria-hidden="true" />
                    <div className="bus-seat-bank">
                      {Array.from({ length: rightCount }, (_, colIndex) =>
                        renderSeat(row[leftCount + colIndex], `${deck.label}-${rowIndex}-r-${colIndex}`),
                      )}
                    </div>
                  </div>
                ))}
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}
