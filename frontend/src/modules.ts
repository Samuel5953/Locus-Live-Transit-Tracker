export interface ModuleDetail {
  description: string;
}

export const moduleDetails: Record<string, ModuleDetail> = {
  identity: { description: 'Accounts, sign-in and role-based access' },
  fleet: { description: 'Operators, buses, drivers and stops' },
  trips: { description: 'Routes, schedules, fares and seat inventory' },
  tracking: { description: 'Live GPS updates and stale-vehicle detection' },
  eta: { description: 'Distance and speed based arrival estimates' },
  planner: { description: 'Multi-bus journeys and transfer planning' },
  booking: { description: 'Seat locks, tickets and QR verification' },
  payments: { description: 'Sandbox checkout and signed webhooks' },
  notifications: { description: 'Reminders, disruptions and alert delivery' },
  feedback: { description: 'Ratings, reports and lost and found' },
  analytics: { description: 'Occupancy prediction and operational metrics' },
  audit: { description: 'Security events and an immutable audit trail' },
};
