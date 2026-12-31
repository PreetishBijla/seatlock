import http from 'k6/http';
import { check, sleep } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';

const BASE = __ENV.BASE_URL || 'http://localhost:28080';
const VUS = Number(__ENV.VUS || 2000);

const confirmed = new Counter('confirmed_bookings');
const rejected = new Counter('rejected_holds');
const retries = new Counter('retries');
const unexpected = new Counter('unexpected_responses');

http.setResponseCallback(http.expectedStatuses(200, 201, 409));

export const options = {
  scenarios: {
    spike: { executor: 'per-vu-iterations', vus: VUS, iterations: 1, maxDuration: '2m' },
  },
  thresholds: {
    confirmed_bookings: ['count==10'],
    unexpected_responses: ['count==0'],
  },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
};

function post(url, body, key) {
  const params = { headers: { 'Content-Type': 'application/json', 'Idempotency-Key': key }, timeout: '30s' };
  let res = http.post(url, JSON.stringify(body), params);
  // Retrying with the same key is safe, even if the first attempt did succeed.
  for (let i = 0; i < 5 && (res.status === 0 || res.status >= 500); i++) {
    retries.add(1);
    sleep(0.5 + Math.random());
    res = http.post(url, JSON.stringify(body), params);
  }
  return res;
}

export function setup() {
  const headers = { 'Content-Type': 'application/json' };
  const event = http.post(`${BASE}/events`,
    JSON.stringify({ name: 'Spike', totalSeats: 10, startTime: '2027-06-01T18:00:00Z' }), { headers }).json();
  const seats = http.get(`${BASE}/events/${event.id}/seats`).json();
  return { run: `${Date.now()}`, seatIds: seats.map((s) => s.id) };
}

export default function (data) {
  const n = exec.vu.idInTest;
  const seatId = data.seatIds[n % data.seatIds.length];
  const hold = post(`${BASE}/bookings/hold`, { userId: `user-${n}`, seatId }, `hold-${data.run}-${n}`);

  if (hold.status === 409) {
    rejected.add(1);
    return;
  }
  if (!check(hold, { 'hold won': (r) => r.status === 201 || r.status === 200 })) {
    unexpected.add(1);
    return;
  }
  const paid = post(`${BASE}/webhooks/payment`, { bookingId: hold.json('bookingId') }, `pay-${data.run}-${n}`);
  if (check(paid, { 'payment confirmed': (r) => r.status === 200 })) {
    confirmed.add(1);
  } else {
    unexpected.add(1);
  }
}
