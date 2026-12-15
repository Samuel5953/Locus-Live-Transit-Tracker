export interface ApiEnvelope<T> {
  success: boolean;
  data: T;
  message: string | null;
  timestamp: string;
}

export interface PlatformInfo {
  name: string;
  version: string;
  environment: string;
  modules: string[];
}

export interface Health {
  status: string;
}

export type Role = 'PASSENGER' | 'DRIVER' | 'OPERATOR' | 'ADMIN';

export interface UserResponse {
  id: string;
  email: string;
  fullName: string;
  phone?: string | null;
  role: Role;
  status: string;
  emailVerified: boolean;
}

export interface AuthResponse {
  userId: string;
  email: string;
  role: Role;
  status: string;
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  refreshExpiresIn: number;
}

export interface OperatorProfile {
  id: string;
  userId: string;
  companyName: string;
  registrationNumber: string;
  status: string;
  rejectionReason?: string | null;
  verifiedAt?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface PendingOperator {
  id: string;
  userId: string;
  email: string;
  fullName: string;
  companyName: string;
  registrationNumber: string;
  status: string;
  createdAt: string;
}

interface StoredTokens {
  accessToken: string;
  refreshToken: string;
}

const TOKEN_KEY = 'smartbus.tokens';

function readTokens(): StoredTokens | null {
  const raw = localStorage.getItem(TOKEN_KEY);
  if (!raw) {
    return null;
  }

  try {
    return JSON.parse(raw) as StoredTokens;
  } catch {
    localStorage.removeItem(TOKEN_KEY);
    return null;
  }
}

export function hasTokens(): boolean {
  return readTokens() !== null;
}

export function getAccessToken(): string | null {
  return readTokens()?.accessToken ?? null;
}

export function clearTokens(): void {
  localStorage.removeItem(TOKEN_KEY);
}

function writeTokens(auth: AuthResponse): void {
  localStorage.setItem(TOKEN_KEY, JSON.stringify({
    accessToken: auth.accessToken,
    refreshToken: auth.refreshToken,
  }));
}

function errorMessage(response: Response, fallback: string): string {
  return response.headers.get('content-type')?.includes('application/json')
    ? 'Request failed'
    : fallback;
}

async function refreshAccess(): Promise<boolean> {
  const tokens = readTokens();
  if (!tokens) {
    return false;
  }

  const response = await fetch('/api/v1/auth/refresh', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
    body: JSON.stringify({ refreshToken: tokens.refreshToken }),
  });

  if (!response.ok) {
    clearTokens();
    return false;
  }

  const envelope = await response.json() as ApiEnvelope<AuthResponse>;
  writeTokens(envelope.data);
  return true;
}

async function request<T>(path: string, options: RequestInit = {}, allowRefresh = true): Promise<T> {
  const tokens = readTokens();
  const headers = new Headers(options.headers);
  headers.set('Accept', 'application/json');
  if (options.body) {
    headers.set('Content-Type', 'application/json');
  }
  if (tokens?.accessToken) {
    headers.set('Authorization', `Bearer ${tokens.accessToken}`);
  }

  const response = await fetch(path, { ...options, headers });

  if (response.status === 401 && allowRefresh && tokens?.refreshToken && await refreshAccess()) {
    return request<T>(path, options, false);
  }

  if (!response.ok) {
    let message = errorMessage(response, `Request failed with status ${response.status}`);
    try {
      const body = await response.json() as ApiEnvelope<unknown>;
      if (body.message) {
        message = body.message;
      }
    } catch {
      if (response.status === 403) {
        message = 'Your role cannot access this resource';
      }
    }
    throw new Error(message);
  }

  return response.json() as Promise<T>;
}

function envelope<T>(response: Promise<ApiEnvelope<T>>): Promise<T> {
  return response.then((body) => {
    if (!body.success) {
      throw new Error(body.message ?? 'Request failed');
    }
    return body.data;
  });
}

export function fetchPlatformInfo(): Promise<ApiEnvelope<PlatformInfo>> {
  return request<ApiEnvelope<PlatformInfo>>('/api/v1/platform/info');
}

export function fetchHealth(): Promise<Health> {
  return request<Health>('/actuator/health');
}

export function login(email: string, password: string): Promise<AuthResponse> {
  return envelope(request<ApiEnvelope<AuthResponse>>('/api/v1/auth/login', {
    method: 'POST',
    body: JSON.stringify({ email, password }),
  })).then((auth) => {
    writeTokens(auth);
    return auth;
  });
}

export interface RegistrationPayload {
  email: string;
  password: string;
  fullName: string;
  role: Role;
  companyName?: string;
  registrationNumber?: string;
}

export function registerUser(payload: RegistrationPayload): Promise<UserResponse> {
  return envelope(request<ApiEnvelope<UserResponse>>('/api/v1/auth/register', {
    method: 'POST',
    body: JSON.stringify(payload),
  }));
}

export async function logoutUser(): Promise<void> {
  const tokens = readTokens();
  if (tokens) {
    try {
      await request('/api/v1/auth/logout', {
        method: 'POST',
        body: JSON.stringify({ refreshToken: tokens.refreshToken }),
      }, false);
    } catch {
      clearTokens();
    }
  }
  clearTokens();
}

export function fetchMe(): Promise<UserResponse> {
  return envelope(request<ApiEnvelope<UserResponse>>('/api/v1/auth/me'));
}

export interface UpdateProfilePayload {
  fullName: string;
  phone?: string;
}

export function updateMyProfile(payload: UpdateProfilePayload): Promise<UserResponse> {
  return envelope(request<ApiEnvelope<UserResponse>>('/api/v1/auth/me', {
    method: 'PATCH',
    body: JSON.stringify(payload),
  }));
}

export interface ChangePasswordPayload {
  currentPassword: string;
  newPassword: string;
}

export function verifyCurrentPassword(currentPassword: string): Promise<void> {
  return envelope(request<ApiEnvelope<void>>('/api/v1/auth/verify-password', {
    method: 'POST',
    body: JSON.stringify({ currentPassword }),
  }));
}

export function changeMyPassword(payload: ChangePasswordPayload): Promise<void> {
  return envelope(request<ApiEnvelope<void>>('/api/v1/auth/change-password', {
    method: 'POST',
    body: JSON.stringify(payload),
  }));
}

export function fetchOperatorProfile(): Promise<OperatorProfile> {
  return envelope(request<ApiEnvelope<OperatorProfile>>('/api/v1/operator/profile'));
}

export function fetchPassengerProfile(): Promise<UserResponse> {
  return envelope(request<ApiEnvelope<UserResponse>>('/api/v1/passenger/profile'));
}

export function fetchPendingOperators(): Promise<PendingOperator[]> {
  return envelope(request<ApiEnvelope<PendingOperator[]>>('/api/v1/admin/operators/pending'));
}

export function approveOperator(id: string): Promise<PendingOperator> {
  return envelope(request<ApiEnvelope<PendingOperator>>(`/api/v1/admin/operators/${id}/approve`, {
    method: 'POST',
  }));
}

export function rejectOperator(id: string, reason?: string): Promise<void> {
  return envelope(request<ApiEnvelope<void>>(`/api/v1/admin/operators/${id}/reject`, {
    method: 'POST',
    body: JSON.stringify({ reason: reason?.trim() || null }),
  }));
}

export interface AdminUserSummary {
  id: string;
  email: string;
  fullName: string;
  phone: string | null;
  role: Role;
  status: string;
  emailVerified: boolean;
  lastLoginAt: string | null;
  createdAt: string;
  operatorId: string | null;
  companyName: string | null;
  registrationNumber: string | null;
  operatorStatus: string | null;
  rejectionReason: string | null;
  bookingCount: number;
  busCount: number;
}

export interface AdminBusSummary {
  id: string;
  operatorId: string;
  companyName: string;
  registrationNumber: string;
  model: string | null;
  busType: string;
  capacity: number;
  hasReservedSeats: boolean;
  active: boolean;
}

export interface AdminUsersOverview {
  totalUsers: number;
  totalCustomers: number;
  totalOperators: number;
  activeAccounts: number;
  pendingOperators: number;
  verifiedOperators: number;
  rejectedOperators: number;
  totalBuses: number;
  availableBuses: number;
  users: AdminUserSummary[];
  declinedOperators: AdminUserSummary[];
  drivers: AdminUserSummary[];
  buses: AdminBusSummary[];
}

export function fetchAdminUsers(): Promise<AdminUsersOverview> {
  return envelope(request<ApiEnvelope<AdminUsersOverview>>('/api/v1/admin/users'));
}

export function deleteAdminUser(userId: string): Promise<void> {
  return envelope(request<ApiEnvelope<void>>(`/api/v1/admin/users/${userId}`, {
    method: 'DELETE',
  }));
}

export function deleteAdminOperator(operatorId: string): Promise<void> {
  return envelope(request<ApiEnvelope<void>>(`/api/v1/admin/operators/${operatorId}`, {
    method: 'DELETE',
  }));
}

export function deleteAdminBus(busId: string): Promise<void> {
  return envelope(request<ApiEnvelope<void>>(`/api/v1/admin/buses/${busId}`, {
    method: 'DELETE',
  }));
}

export type BusType = 'AC_SEATER' | 'NON_AC_SEATER' | 'AC_SLEEPER' | 'NON_AC_SLEEPER';

export interface Bus {
  id: string;
  registrationNumber: string;
  model: string | null;
  busType: BusType;
  capacity: number;
  hasReservedSeats: boolean;
  gpsDeviceId: string | null;
  active: boolean;
}

export interface BusInput {
  registrationNumber: string;
  model: string;
  busType: BusType;
  capacity: number;
  hasReservedSeats: boolean;
  gpsDeviceId: string;
  active: boolean;
}

export interface BusStop {
  id: string;
  code: string;
  name: string;
  address: string | null;
  latitude: number;
  longitude: number;
  active: boolean;
}

export interface BusStopInput {
  code: string;
  name: string;
  address: string;
  latitude: number;
  longitude: number;
  active: boolean;
}

export interface RouteStop {
  stopId: string;
  code: string;
  name: string;
  stopSequence: number;
  distanceFromOriginKm: number;
  dwellSeconds: number;
}

export interface Route {
  id: string;
  code: string;
  name: string;
  originStopId: string;
  destinationStopId: string;
  distanceKm: number;
  active: boolean;
  stops: RouteStop[];
}

export interface RouteStopInput {
  stopId: string;
  distanceFromOriginKm: number;
  dwellSeconds: number;
}

export interface RouteInput {
  code: string;
  name: string;
  distanceKm: number;
  active: boolean;
  stops: RouteStopInput[];
}

export interface Driver {
  id: string;
  userId: string;
  email: string;
  fullName: string;
  phone: string | null;
  licenseNumber: string;
  dateOfBirth: string | null;
  joiningDate: string | null;
  status: string;
}

export interface DriverInput {
  email: string;
  password: string;
  fullName: string;
  phone: string;
  licenseNumber: string;
  dateOfBirth: string;
  joiningDate: string;
}

export interface DriverUpdateInput {
  email: string;
  password?: string;
  fullName: string;
  phone: string;
  licenseNumber: string;
  dateOfBirth: string;
  joiningDate: string;
  status: string;
}

export interface Schedule {
  id: string;
  routeId: string;
  busId: string;
  departureTime: string;
  durationMinutes: number;
  daysOfWeek: number[];
  fareAmount: number;
  currency: string;
  seatLayoutCode: string | null;
  active: boolean;
}

export interface ScheduleInput {
  routeId: string;
  busId: string;
  departureTime: string;
  durationMinutes: number;
  daysOfWeek: number[];
  fareAmount: number;
  currency: string;
  seatLayoutCode: string;
  active: boolean;
}

export interface Trip {
  id: string;
  scheduleId: string;
  routeId: string;
  busId: string;
  driverId: string | null;
  serviceDate: string;
  plannedDeparture: string;
  plannedArrival: string;
  status: string;
  gpsStatus: string;
  seatCount: number;
}

export interface TripInput {
  scheduleId: string;
  serviceDate: string;
  driverId: string | null;
}

export interface TripUpdateInput extends TripInput {
  status: string;
}

export interface Seat {
  seatNumber: string;
  seatType: string;
  status: string;
}

function operatorGet<T>(path: string): Promise<T> {
  return envelope(request<ApiEnvelope<T>>(path));
}

function operatorPost<T>(path: string, payload: unknown): Promise<T> {
  return envelope(request<ApiEnvelope<T>>(path, {
    method: 'POST',
    body: JSON.stringify(payload),
  }));
}

function operatorPut<T>(path: string, payload: unknown): Promise<T> {
  return envelope(request<ApiEnvelope<T>>(path, {
    method: 'PUT',
    body: JSON.stringify(payload),
  }));
}

function operatorDelete(path: string): Promise<void> {
  return envelope(request<ApiEnvelope<void>>(path, {
    method: 'DELETE',
  }));
}

export function fetchBuses(): Promise<Bus[]> {
  return operatorGet<Bus[]>('/api/v1/operator/buses');
}

export function createBus(payload: BusInput): Promise<Bus> {
  return operatorPost<Bus>('/api/v1/operator/buses', payload);
}

export function updateBus(id: string, payload: BusInput): Promise<Bus> {
  return operatorPut<Bus>(`/api/v1/operator/buses/${id}`, payload);
}

export function deleteBus(id: string): Promise<void> {
  return operatorDelete(`/api/v1/operator/buses/${id}`);
}

export function fetchStops(): Promise<BusStop[]> {
  return operatorGet<BusStop[]>('/api/v1/operator/stops');
}

export function createStop(payload: BusStopInput): Promise<BusStop> {
  return operatorPost<BusStop>('/api/v1/operator/stops', payload);
}

export function updateStop(id: string, payload: BusStopInput): Promise<BusStop> {
  return operatorPut<BusStop>(`/api/v1/operator/stops/${id}`, payload);
}

export function deleteStop(id: string): Promise<void> {
  return operatorDelete(`/api/v1/operator/stops/${id}`);
}

export function fetchRoutes(): Promise<Route[]> {
  return operatorGet<Route[]>('/api/v1/operator/routes');
}

export function createRoute(payload: RouteInput): Promise<Route> {
  return operatorPost<Route>('/api/v1/operator/routes', payload);
}

export function updateRoute(id: string, payload: RouteInput): Promise<Route> {
  return operatorPut<Route>(`/api/v1/operator/routes/${id}`, payload);
}

export function deleteRoute(id: string): Promise<void> {
  return operatorDelete(`/api/v1/operator/routes/${id}`);
}

export function fetchDrivers(): Promise<Driver[]> {
  return operatorGet<Driver[]>('/api/v1/operator/drivers');
}

export function createDriver(payload: DriverInput): Promise<Driver> {
  return operatorPost<Driver>('/api/v1/operator/drivers', payload);
}

export function updateDriver(id: string, payload: DriverUpdateInput): Promise<Driver> {
  return operatorPut<Driver>(`/api/v1/operator/drivers/${id}`, payload);
}

export function deleteDriver(id: string): Promise<void> {
  return operatorDelete(`/api/v1/operator/drivers/${id}`);
}

export function fetchSchedules(): Promise<Schedule[]> {
  return operatorGet<Schedule[]>('/api/v1/operator/schedules');
}

export function createSchedule(payload: ScheduleInput): Promise<Schedule> {
  return operatorPost<Schedule>('/api/v1/operator/schedules', payload);
}

export function updateSchedule(id: string, payload: ScheduleInput): Promise<Schedule> {
  return operatorPut<Schedule>(`/api/v1/operator/schedules/${id}`, payload);
}

export function deleteSchedule(id: string): Promise<void> {
  return operatorDelete(`/api/v1/operator/schedules/${id}`);
}

export function fetchTrips(): Promise<Trip[]> {
  return operatorGet<Trip[]>('/api/v1/operator/trips');
}

export function createTrip(payload: TripInput): Promise<Trip> {
  return operatorPost<Trip>('/api/v1/operator/trips', payload);
}

export function updateTrip(id: string, payload: TripUpdateInput): Promise<Trip> {
  return operatorPut<Trip>(`/api/v1/operator/trips/${id}`, payload);
}

export function deleteTrip(id: string): Promise<void> {
  return operatorDelete(`/api/v1/operator/trips/${id}`);
}

export function fetchTripSeats(tripId: string): Promise<Seat[]> {
  return operatorGet<Seat[]>(`/api/v1/operator/trips/${tripId}/seats`);
}

export interface DriverProfile {
  driverId: string;
  userId: string;
  email: string;
  fullName: string;
  licenseNumber: string;
  operatorId: string;
  operatorName: string;
  status: string;
}

export interface DriverTrip {
  id: string;
  scheduleId: string | null;
  routeId: string;
  routeCode: string | null;
  routeName: string | null;
  busId: string;
  busRegistration: string | null;
  driverId: string | null;
  serviceDate: string;
  plannedDeparture: string;
  plannedArrival: string;
  actualDeparture: string | null;
  actualArrival: string | null;
  status: string;
  gpsStatus: string;
  currentLatitude: number | null;
  currentLongitude: number | null;
  lastLocationAt: string | null;
  seatCount: number;
}

export interface LocationPayload {
  latitude: number;
  longitude: number;
  speedKmh?: number | null;
  headingDeg?: number | null;
  accuracyM?: number | null;
  recordedAt?: string;
}

export interface LiveTrip {
  tripId: string;
  operatorId: string;
  routeId: string;
  routeCode: string | null;
  routeName: string | null;
  busId: string;
  busRegistration: string | null;
  driverId: string | null;
  driverName: string | null;
  status: string;
  gpsStatus: string;
  latitude: number | null;
  longitude: number | null;
  speedKmh: number | null;
  headingDeg: number | null;
  accuracyM: number | null;
  source: string | null;
  recordedAt: string | null;
  lastLocationAt: string | null;
  plannedDeparture: string;
  plannedArrival: string;
  staleAfterSeconds: number;
}

export interface DemoStart {
  operatorEmail: string;
  driverEmail: string;
  password: string;
  tripIds: string[];
  liveTrips: number;
  staleTrips: number;
}

export function fetchDriverProfile(): Promise<DriverProfile> {
  return operatorGet<DriverProfile>('/api/v1/driver/profile');
}

export function fetchDriverTrips(): Promise<DriverTrip[]> {
  return operatorGet<DriverTrip[]>('/api/v1/driver/trips');
}

export function startDriverTrip(tripId: string): Promise<DriverTrip> {
  return operatorPost<DriverTrip>(`/api/v1/driver/trips/${tripId}/start`, {});
}

export function completeDriverTrip(tripId: string): Promise<DriverTrip> {
  return operatorPost<DriverTrip>(`/api/v1/driver/trips/${tripId}/complete`, {});
}

export function sendDriverLocation(tripId: string, payload: LocationPayload): Promise<unknown> {
  return operatorPost<unknown>(`/api/v1/driver/trips/${tripId}/location`, payload);
}

export interface DriverLeave {
  id: string;
  driverId: string;
  driverName: string | null;
  driverEmail: string | null;
  licenseNumber: string | null;
  startDate: string;
  endDate: string;
  reason: string;
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED' | string;
  operatorNote: string | null;
  reviewedAt: string | null;
  createdAt: string;
}

export interface DriverLeavePayload {
  startDate: string;
  endDate: string;
  reason: string;
}

export type GrievanceCategory =
  | 'SCHEDULE_ISSUE'
  | 'VEHICLE_CONDITION'
  | 'ROUTE_HAZARD'
  | 'PASSENGER_ISSUE'
  | 'OTHER';

export interface DriverGrievance {
  id: string;
  driverId: string;
  driverName: string | null;
  driverEmail: string | null;
  tripId: string;
  routeCode: string | null;
  routeName: string | null;
  serviceDate: string | null;
  category: GrievanceCategory | string;
  subject: string;
  description: string;
  status: 'OPEN' | 'IN_REVIEW' | 'RESOLVED' | string;
  resolutionNote: string | null;
  resolvedAt: string | null;
  createdAt: string;
}

export interface DriverGrievancePayload {
  tripId: string;
  category: GrievanceCategory;
  subject: string;
  description: string;
}

export function fetchDriverLeaves(): Promise<DriverLeave[]> {
  return operatorGet<DriverLeave[]>('/api/v1/driver/leaves');
}

export function requestDriverLeave(payload: DriverLeavePayload): Promise<DriverLeave> {
  return operatorPost<DriverLeave>('/api/v1/driver/leaves', payload);
}

export function cancelDriverLeave(leaveId: string): Promise<DriverLeave> {
  return operatorPost<DriverLeave>(`/api/v1/driver/leaves/${leaveId}/cancel`, {});
}

export function fetchDriverGrievances(): Promise<DriverGrievance[]> {
  return operatorGet<DriverGrievance[]>('/api/v1/driver/grievances');
}

export function submitDriverGrievance(payload: DriverGrievancePayload): Promise<DriverGrievance> {
  return operatorPost<DriverGrievance>('/api/v1/driver/grievances', payload);
}

export function fetchOperatorLeaves(): Promise<DriverLeave[]> {
  return operatorGet<DriverLeave[]>('/api/v1/operator/leaves');
}

export function decideOperatorLeave(
  leaveId: string,
  payload: { status: 'APPROVED' | 'REJECTED'; note?: string },
): Promise<DriverLeave> {
  return operatorPost<DriverLeave>(`/api/v1/operator/leaves/${leaveId}/decision`, payload);
}

export function fetchOperatorGrievances(): Promise<DriverGrievance[]> {
  return operatorGet<DriverGrievance[]>('/api/v1/operator/grievances');
}

export function updateOperatorGrievanceStatus(
  grievanceId: string,
  payload: { status: 'IN_REVIEW' | 'RESOLVED'; note?: string },
): Promise<DriverGrievance> {
  return operatorPost<DriverGrievance>(`/api/v1/operator/grievances/${grievanceId}/status`, payload);
}

export function fetchLiveTrips(): Promise<LiveTrip[]> {
  return operatorGet<LiveTrip[]>('/api/v1/tracking/live');
}

export function startDemoTracking(): Promise<DemoStart> {
  return operatorPost<DemoStart>('/api/v1/admin/demo/tracking', {});
}

export interface StopSummary {
  id: string;
  code: string;
  name: string;
  address: string | null;
  latitude: number;
  longitude: number;
}

export interface RouteStopSummary {
  stopId: string;
  code: string | null;
  name: string | null;
  latitude: number | null;
  longitude: number | null;
  stopSequence: number;
  distanceFromOriginKm: number;
}

export interface TripSearchResult {
  tripId: string;
  routeId: string;
  routeCode: string;
  routeName: string;
  operatorName: string | null;
  busRegistration: string | null;
  serviceDate: string;
  status: string;
  gpsStatus: string;
  fareAmount: number | null;
  currency: string | null;
  availableSeats: number;
  hasReservedSeats: boolean;
  origin: RouteStopSummary;
  destination: RouteStopSummary;
  distanceKm: number;
  scheduledDepartureAtOrigin: string;
  scheduledArrivalAtDestination: string;
  estimatedDepartureAtOrigin: string | null;
  estimatedArrivalAtDestination: string | null;
  delaySeconds: number | null;
  etaAvailable: boolean;
  etaConfidence: string | null;
}

export interface RouteStopDetail {
  stopId: string;
  code: string | null;
  name: string | null;
  address: string | null;
  latitude: number | null;
  longitude: number | null;
  stopSequence: number;
  distanceFromOriginKm: number;
  dwellSeconds: number;
}

export interface ScheduleDetail {
  scheduleId: string;
  departureTime: string;
  durationMinutes: number;
  daysOfWeek: number[];
  fareAmount: number;
  currency: string;
  seatLayoutCode: string | null;
  active: boolean;
}

export interface LiveVehicle {
  tripId: string;
  busRegistration: string | null;
  status: string;
  gpsStatus: string;
  latitude: number | null;
  longitude: number | null;
  speedKmh: number | null;
  recordedAt: string | null;
}

export interface RouteDetail {
  routeId: string;
  code: string;
  name: string;
  operatorName: string | null;
  distanceKm: number;
  active: boolean;
  stops: RouteStopDetail[];
  schedules: ScheduleDetail[];
  liveVehicles: LiveVehicle[];
}

export interface TripEta {
  tripId: string;
  routeId: string;
  routeCode: string;
  destinationStopId: string;
  destinationStopName: string | null;
  gpsStatus: string;
  scheduledArrival: string;
  estimatedArrival: string | null;
  delaySeconds: number | null;
  distanceRemainingKm: number | null;
  traveledDistanceKm: number | null;
  effectiveSpeedKmh: number | null;
  confidence: string | null;
  etaAvailable: boolean;
  generatedAt: string;
}

export function searchStops(query: string): Promise<StopSummary[]> {
  const params = new URLSearchParams();
  if (query.trim()) {
    params.set('query', query.trim());
  }
  const suffix = params.toString();
  return operatorGet<StopSummary[]>(`/api/v1/passenger/stops${suffix ? `?${suffix}` : ''}`);
}

export function searchTrips(
  originStopId: string,
  destinationStopId: string,
  date: string,
): Promise<TripSearchResult[]> {
  const params = new URLSearchParams({
    originStopId,
    destinationStopId,
    date,
  });
  return operatorGet<TripSearchResult[]>(`/api/v1/passenger/search?${params.toString()}`);
}

export function fetchRouteDetail(routeId: string): Promise<RouteDetail> {
  return operatorGet<RouteDetail>(`/api/v1/passenger/routes/${routeId}`);
}

export function fetchTripEta(tripId: string, destinationStopId: string): Promise<TripEta> {
  const params = new URLSearchParams({ destinationStopId });
  return operatorGet<TripEta>(`/api/v1/passenger/trips/${tripId}/eta?${params.toString()}`);
}

export interface BookingSeat {
  seatNumber: string;
  fareAmount: number;
}

export interface Ticket {
  ticketId: string;
  seatNumber: string | null;
  passengerName: string;
  qrCode: string | null;
  qrNonce: string;
  status: string;
  issuedAt: string;
  expiresAt: string;
}

export interface Booking {
  bookingId: string;
  reference: string;
  status: string;
  tripId: string;
  routeId: string | null;
  routeCode: string | null;
  routeName: string | null;
  boardingStopId: string;
  boardingStopName: string | null;
  alightingStopId: string;
  alightingStopName: string | null;
  passengerCount: number;
  fareAmount: number;
  currency: string;
  expiresAt: string | null;
  createdAt: string;
  seats: BookingSeat[];
  tickets: Ticket[];
}

export interface BookingPayload {
  tripId: string;
  boardingStopId: string;
  alightingStopId: string;
  passengerCount: number;
  seatNumbers: string[];
}

export function fetchPassengerTripSeats(tripId: string): Promise<Seat[]> {
  return operatorGet<Seat[]>(`/api/v1/passenger/trips/${tripId}/seats`);
}

export function createBooking(payload: BookingPayload): Promise<Booking> {
  return operatorPost<Booking>('/api/v1/passenger/bookings', payload);
}

export function fetchBookings(): Promise<Booking[]> {
  return operatorGet<Booking[]>('/api/v1/passenger/bookings');
}

export function fetchBooking(bookingId: string): Promise<Booking> {
  return operatorGet<Booking>(`/api/v1/passenger/bookings/${bookingId}`);
}

export function confirmBooking(bookingId: string): Promise<Booking> {
  return operatorPost<Booking>(`/api/v1/passenger/bookings/${bookingId}/confirm`, {});
}

export function cancelBooking(bookingId: string, reason?: string): Promise<Booking> {
  const params = new URLSearchParams();
  if (reason) {
    params.set('reason', reason);
  }
  const suffix = params.toString();
  return operatorPost<Booking>(
    `/api/v1/passenger/bookings/${bookingId}/cancel${suffix ? `?${suffix}` : ''}`,
    {},
  );
}

export interface TicketPublicKey {
  algorithm: string;
  publicKey: string;
}

export interface VerifyTicketResult {
  result: 'ACCEPTED' | 'REJECTED';
  message: string;
  ticketId: string | null;
  passengerName: string | null;
  seatNumber: string | null;
  tripId: string | null;
  verifiedAt: string;
}

export interface OfflineValidation {
  qrCode: string;
  tripId: string;
  verifiedAt?: string;
  deviceId?: string;
}

export interface OfflineSyncResult {
  accepted: number;
  rejected: number;
  results: VerifyTicketResult[];
}

export function fetchTicketPublicKey(): Promise<TicketPublicKey> {
  return operatorGet<TicketPublicKey>('/api/v1/driver/tickets/public-key');
}

export function verifyTicket(payload: OfflineValidation): Promise<VerifyTicketResult> {
  return operatorPost<VerifyTicketResult>('/api/v1/driver/tickets/verify', payload);
}

export function syncOfflineTickets(validations: OfflineValidation[]): Promise<OfflineSyncResult> {
  return operatorPost<OfflineSyncResult>('/api/v1/driver/tickets/verify/offline-sync', { validations });
}

export interface PaymentRefund {
  refundId: string;
  amount: number;
  status: string;
  providerRefundId: string | null;
  reason: string | null;
  processedAt: string | null;
}

export interface Checkout {
  paymentId: string;
  bookingId: string;
  provider: string;
  intentId: string;
  amount: number;
  currency: string;
  status: string;
  bookingExpiresAt: string | null;
}

export interface Payment {
  paymentId: string;
  bookingId: string;
  provider: string;
  intentId: string;
  amount: number;
  currency: string;
  status: string;
  failureReason: string | null;
  paidAt: string | null;
  createdAt: string;
  refunds: PaymentRefund[];
}

export function startCheckout(bookingId: string): Promise<Checkout> {
  return operatorPost<Checkout>(`/api/v1/passenger/bookings/${bookingId}/checkout`, {});
}

export function fetchPayment(bookingId: string): Promise<Payment> {
  return operatorGet<Payment>(`/api/v1/passenger/bookings/${bookingId}/payment`);
}

export function sandboxConfirm(paymentId: string, outcome: 'SUCCEEDED' | 'FAILED'): Promise<Payment> {
  return operatorPost<Payment>(
    `/api/v1/passenger/payments/${paymentId}/sandbox-confirm?outcome=${outcome}`,
    {},
  );
}

export function refundBooking(bookingId: string, reason?: string): Promise<Payment> {
  const params = new URLSearchParams();
  if (reason) {
    params.set('reason', reason);
  }
  const suffix = params.toString();
  return operatorPost<Payment>(
    `/api/v1/passenger/bookings/${bookingId}/refund${suffix ? `?${suffix}` : ''}`,
    {},
  );
}

export interface AppNotification {
  id: string;
  tripId: string | null;
  type: string;
  title: string;
  body: string;
  data: Record<string, unknown>;
  channel: string;
  readAt: string | null;
  createdAt: string;
}

export function fetchNotifications(unreadOnly = false): Promise<AppNotification[]> {
  return operatorGet<AppNotification[]>(`/api/v1/notifications?unreadOnly=${unreadOnly}`);
}

export function fetchUnreadNotificationCount(): Promise<{ count: number }> {
  return operatorGet<{ count: number }>('/api/v1/notifications/unread-count');
}

export function markNotificationRead(notificationId: string): Promise<AppNotification> {
  return envelope(request<ApiEnvelope<AppNotification>>(
    `/api/v1/notifications/${notificationId}/read`,
    { method: 'PATCH' },
  ));
}

export function markAllNotificationsRead(): Promise<{ updated: number }> {
  return envelope(request<ApiEnvelope<{ updated: number }>>('/api/v1/notifications/read-all', {
    method: 'PATCH',
  }));
}

export interface Reminder {
  id: string;
  tripId: string;
  stopId: string;
  stopName: string | null;
  minutesBefore: number;
  status: string;
  estimatedArrival: string | null;
  etaAvailable: boolean;
  createdAt: string;
}

export interface ReminderPayload {
  tripId: string;
  stopId: string;
  minutesBefore: number;
}

export function fetchReminders(): Promise<Reminder[]> {
  return operatorGet<Reminder[]>('/api/v1/passenger/reminders');
}

export function createReminder(payload: ReminderPayload): Promise<Reminder> {
  return operatorPost<Reminder>('/api/v1/passenger/reminders', payload);
}

export function cancelReminder(reminderId: string): Promise<Reminder> {
  return operatorPost<Reminder>(`/api/v1/passenger/reminders/${reminderId}/cancel`, {});
}

export type DisruptionType = 'DELAY' | 'BREAKDOWN' | 'ROUTE_CHANGE' | 'SKIPPED_STOP' | 'CANCELLATION';
export type DisruptionSeverity = 'LOW' | 'MEDIUM' | 'HIGH';

export interface Disruption {
  id: string;
  operatorId: string;
  tripId: string | null;
  routeId: string | null;
  type: DisruptionType;
  severity: DisruptionSeverity;
  description: string | null;
  startsAt: string;
  endsAt: string | null;
  active: boolean;
  createdAt: string;
}

export interface DisruptionPayload {
  tripId?: string | null;
  routeId?: string | null;
  type: DisruptionType;
  severity: DisruptionSeverity;
  description?: string;
  startsAt?: string;
  endsAt?: string;
}

export function fetchActiveDisruptions(params: { routeId?: string; tripId?: string } = {}): Promise<Disruption[]> {
  const search = new URLSearchParams();
  if (params.routeId) {
    search.set('routeId', params.routeId);
  }
  if (params.tripId) {
    search.set('tripId', params.tripId);
  }
  const suffix = search.toString();
  return operatorGet<Disruption[]>(`/api/v1/passenger/disruptions${suffix ? `?${suffix}` : ''}`);
}

export function fetchOperatorDisruptions(): Promise<Disruption[]> {
  return operatorGet<Disruption[]>('/api/v1/operator/disruptions');
}

export function createDisruption(payload: DisruptionPayload): Promise<Disruption> {
  return operatorPost<Disruption>('/api/v1/operator/disruptions', payload);
}

export function updateDisruption(disruptionId: string, payload: DisruptionPayload): Promise<Disruption> {
  return operatorPut<Disruption>(`/api/v1/operator/disruptions/${disruptionId}`, payload);
}

export function resolveDisruption(disruptionId: string): Promise<Disruption> {
  return operatorPost<Disruption>(`/api/v1/operator/disruptions/${disruptionId}/resolve`, {});
}

export function deleteDisruption(disruptionId: string): Promise<void> {
  return operatorDelete(`/api/v1/operator/disruptions/${disruptionId}`);
}

export interface JourneyLeg {
  tripId: string;
  routeId: string;
  routeCode: string | null;
  routeName: string | null;
  operatorName: string | null;
  busRegistration: string | null;
  originStopId: string;
  originStopCode: string | null;
  originStopName: string | null;
  destinationStopId: string;
  destinationStopCode: string | null;
  destinationStopName: string | null;
  departureAt: string;
  arrivalAt: string;
  fareAmount: number | null;
  currency: string | null;
  availableSeats: number;
}

export interface JourneyPlan {
  legs: JourneyLeg[];
  transfers: number;
  departureAt: string;
  arrivalAt: string;
  durationSeconds: number;
  totalFare: number | null;
  currency: string | null;
}

export function planJourney(
  originStopId: string,
  destinationStopId: string,
  date: string,
  maxTransfers?: number,
): Promise<JourneyPlan[]> {
  const params = new URLSearchParams({ originStopId, destinationStopId, date });
  if (maxTransfers !== undefined) {
    params.set('maxTransfers', String(maxTransfers));
  }
  return operatorGet<JourneyPlan[]>(`/api/v1/passenger/journeys?${params.toString()}`);
}

export interface TripOccupancy {
  tripId: string;
  capacity: number;
  bookedSeats: number;
  predictedPassengers: number;
  occupancyPercent: number;
  level: 'LOW' | 'MEDIUM' | 'HIGH';
  basis: 'OBSERVED' | 'HISTORICAL' | 'BOOKINGS';
  sampleSize: number;
  asOf: string;
}

export function fetchTripOccupancy(tripId: string): Promise<TripOccupancy> {
  return operatorGet<TripOccupancy>(`/api/v1/passenger/trips/${tripId}/occupancy`);
}

export function reportTripOccupancy(tripId: string, passengerCount: number): Promise<TripOccupancy> {
  return operatorPost<TripOccupancy>(`/api/v1/driver/trips/${tripId}/occupancy`, { passengerCount });
}

export type TripAlertType = 'DEVIATION' | 'STOPPAGE';
export type TripAlertSeverity = 'LOW' | 'MEDIUM' | 'HIGH';

export interface TripAlert {
  id: string;
  tripId: string;
  operatorId: string;
  type: TripAlertType;
  severity: TripAlertSeverity;
  status: string;
  detail: string | null;
  detectedAt: string;
  lastSeenAt: string;
  resolvedAt: string | null;
}

export function fetchOperatorTripAlerts(status?: string): Promise<TripAlert[]> {
  const params = new URLSearchParams();
  if (status) {
    params.set('status', status);
  }
  const suffix = params.toString();
  return operatorGet<TripAlert[]>(`/api/v1/operator/alerts${suffix ? `?${suffix}` : ''}`);
}

export function resolveTripAlert(alertId: string): Promise<TripAlert> {
  return operatorPost<TripAlert>(`/api/v1/operator/alerts/${alertId}/resolve`, {});
}

export function fetchTripAlerts(tripId: string): Promise<TripAlert[]> {
  return operatorGet<TripAlert[]>(`/api/v1/passenger/trips/${tripId}/alerts`);
}

export interface AnalyticsSummary {
  from: string;
  to: string;
  tripCount: number;
  completedTrips: number;
  cancelledTrips: number;
  confirmedBookings: number;
  passengers: number;
  grossRevenue: number;
  refundedAmount: number;
  netRevenue: number;
  averageRating: number;
  feedbackCount: number;
  averageOccupancy: number;
  onTimeRate: number;
}

export interface RouteAnalytics {
  routeId: string;
  routeCode: string | null;
  routeName: string | null;
  trips: number;
  confirmedBookings: number;
  passengers: number;
  revenue: number;
  averageRating: number;
  averageOccupancy: number;
}

function analyticsRange(from?: string, to?: string): string {
  const params = new URLSearchParams();
  if (from) {
    params.set('from', from);
  }
  if (to) {
    params.set('to', to);
  }
  const suffix = params.toString();
  return suffix ? `?${suffix}` : '';
}

export function fetchAnalyticsSummary(from?: string, to?: string): Promise<AnalyticsSummary> {
  return operatorGet<AnalyticsSummary>(`/api/v1/operator/analytics/summary${analyticsRange(from, to)}`);
}

export function fetchRouteAnalytics(from?: string, to?: string): Promise<RouteAnalytics[]> {
  return operatorGet<RouteAnalytics[]>(`/api/v1/operator/analytics/routes${analyticsRange(from, to)}`);
}

export interface Feedback {
  id: string;
  userId: string;
  tripId: string | null;
  busId: string | null;
  rating: number;
  comment: string | null;
  status: string;
  createdAt: string;
}

export interface FeedbackSummary {
  averageRating: number;
  count: number;
  distribution: Record<string, number>;
}

export interface FeedbackPayload {
  tripId?: string | null;
  busId?: string | null;
  rating: number;
  comment?: string;
}

export function createFeedback(payload: FeedbackPayload): Promise<Feedback> {
  return operatorPost<Feedback>('/api/v1/passenger/feedback', payload);
}

export function fetchMyFeedback(): Promise<Feedback[]> {
  return operatorGet<Feedback[]>('/api/v1/passenger/feedback');
}

export function fetchOperatorFeedback(): Promise<Feedback[]> {
  return operatorGet<Feedback[]>('/api/v1/operator/feedback');
}

export function fetchFeedbackSummary(): Promise<FeedbackSummary> {
  return operatorGet<FeedbackSummary>('/api/v1/operator/feedback/summary');
}

export interface LostItem {
  id: string;
  reporterId: string;
  tripId: string | null;
  stopId: string | null;
  itemName: string;
  description: string | null;
  contactPhone: string | null;
  status: string;
  reportedAt: string;
  resolvedAt: string | null;
}

export interface LostItemPayload {
  tripId?: string | null;
  stopId?: string | null;
  itemName: string;
  description?: string;
  contactPhone?: string;
}

export function reportLostItem(payload: LostItemPayload): Promise<LostItem> {
  return operatorPost<LostItem>('/api/v1/passenger/lost-items', payload);
}

export function fetchMyLostItems(): Promise<LostItem[]> {
  return operatorGet<LostItem[]>('/api/v1/passenger/lost-items');
}

export function closeLostItem(itemId: string): Promise<LostItem> {
  return operatorPost<LostItem>(`/api/v1/passenger/lost-items/${itemId}/close`, {});
}

export function fetchOperatorLostItems(): Promise<LostItem[]> {
  return operatorGet<LostItem[]>('/api/v1/operator/lost-items');
}

export function updateLostItemStatus(itemId: string, status: string): Promise<LostItem> {
  return operatorPost<LostItem>(`/api/v1/operator/lost-items/${itemId}/status`, { status });
}
