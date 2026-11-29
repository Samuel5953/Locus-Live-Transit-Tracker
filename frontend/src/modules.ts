export interface ModuleDetail {
  description: string;
  phase: number;
}

export const moduleDetails: Record<string, ModuleDetail> = {
  identity: { description: 'Accounts, JWT auth and role-based access', phase: 2 },
  fleet: { description: 'Operators, buses, drivers and stops', phase: 3 },
  trips: { description: 'Routes, schedules, fares and seat inventory', phase: 3 },
  tracking: { description: 'Live GPS ingest, WebSocket fan-out and stale detection', phase: 4 },
  eta: { description: 'Distance and speed based arrival estimates', phase: 5 },
  planner: { description: 'Multi-bus journey graph and transfer planning', phase: 8 },
  booking: { description: 'Seat locks, tickets and QR verification', phase: 6 },
  payments: { description: 'Sandbox checkout and signed webhooks', phase: 7 },
  notifications: { description: 'Reminders, disruptions and alert fan-out', phase: 7 },
  feedback: { description: 'Ratings, reports and lost and found', phase: 8 },
  analytics: { description: 'Occupancy prediction and operational metrics', phase: 8 },
  audit: { description: 'Security events and immutable audit trail', phase: 2 },
};
