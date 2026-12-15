const ISO_DATE_PATTERN = /^(\d{4})-(\d{2})-(\d{2})$/;

function pad2(value: number): string {
  return String(value).padStart(2, '0');
}

function formatUtcIsoDate(date: Date): string {
  return `${date.getUTCFullYear()}-${pad2(date.getUTCMonth() + 1)}-${pad2(date.getUTCDate())}`;
}

function shiftUtcYears(years: number): string {
  const now = new Date();
  const shifted = new Date(Date.UTC(
    now.getUTCFullYear() + years,
    now.getUTCMonth(),
    now.getUTCDate(),
  ));
  return formatUtcIsoDate(shifted);
}

export function localDateInput(offsetDays = 0): string {
  const now = new Date();
  now.setDate(now.getDate() + offsetDays);
  const local = new Date(now.getTime() - now.getTimezoneOffset() * 60000);
  return local.toISOString().slice(0, 10);
}

export function formatDate(value: string | null | undefined, emptyFallback = '—'): string {
  if (!value) {
    return emptyFallback;
  }
  const match = ISO_DATE_PATTERN.exec(value.trim());
  if (match) {
    return `${match[3]}/${match[2]}/${match[1]}`;
  }
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) {
    return emptyFallback;
  }
  return `${pad2(parsed.getDate())}/${pad2(parsed.getMonth() + 1)}/${parsed.getFullYear()}`;
}

export function formatTime(value: string | null | undefined, emptyFallback = '—'): string {
  if (!value) {
    return emptyFallback;
  }
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) {
    return emptyFallback;
  }
  return parsed.toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit' });
}

export function formatDateTime(value: string | null | undefined, emptyFallback = '—'): string {
  if (!value) {
    return emptyFallback;
  }
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) {
    return emptyFallback;
  }
  const datePart = `${pad2(parsed.getDate())}/${pad2(parsed.getMonth() + 1)}/${parsed.getFullYear()}`;
  const timePart = parsed.toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit' });
  return `${datePart}, ${timePart}`;
}

export function isIsoDateInBounds(value: string, min: string, max: string): boolean {
  const match = ISO_DATE_PATTERN.exec(value.trim());
  if (!match) {
    return false;
  }
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const check = new Date(Date.UTC(year, month - 1, day));
  if (
    check.getUTCFullYear() !== year
    || check.getUTCMonth() + 1 !== month
    || check.getUTCDate() !== day
  ) {
    return false;
  }
  const normalized = value.trim();
  return normalized >= min && normalized <= max;
}

export function driverBirthDateBounds(): { min: string; max: string } {
  return {
    min: shiftUtcYears(-100),
    max: shiftUtcYears(-21),
  };
}

export function driverJoiningDateBounds(): { min: string; max: string } {
  return {
    min: '1950-01-01',
    max: shiftUtcYears(1),
  };
}

export function tripServiceDateBounds(): { min: string; max: string } {
  return {
    min: localDateInput(),
    max: shiftUtcYears(2),
  };
}

export function searchDateBounds(): { min: string; max: string } {
  return {
    min: localDateInput(),
    max: shiftUtcYears(2),
  };
}

export function analyticsDateBounds(): { min: string; max: string } {
  return {
    min: '2020-01-01',
    max: shiftUtcYears(1),
  };
}

export function leaveDateBounds(): { min: string; max: string } {
  return {
    min: localDateInput(),
    max: shiftUtcYears(1),
  };
}
