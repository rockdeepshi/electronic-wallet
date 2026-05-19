// Stress test: stair-step from 50 → 500 concurrent users.
//
// Goal: find the BREAKING POINT — the load level at which latency degrades
// significantly or the error rate climbs. The "knee" in the latency curve
// tells you the system's max sustainable capacity.
//
// Watch for:
//   - p95 latency suddenly jumping by an order of magnitude
//   - error rate climbing above ~5%
//   - DB connection pool exhaustion (visible in /actuator/metrics)
//   - HTTP 503 / 504 / connection refused
//
// Run:
//   bash scripts/seed-perf-data.sh
//   set -a && source target/perf.env && set +a
//   k6 run perf/03-stress.js

import http from 'k6/http';
import { check, sleep } from 'k6';
import { Trend, Rate } from 'k6/metrics';
import { BASE_URL, setupAuth, authHeaders, FROM_ACCOUNT_ID, TO_ACCOUNT_ID, TRANSACTION_PAGE_SIZE } from './lib/common.js';

const transferLatency = new Trend('transfer_latency', true);
const transferErrors = new Rate('transfer_errors');
const transactionsLatency = new Trend('transactions_latency', true);

export const options = {
    stages: [
        { duration: '1m', target: 50  },
        { duration: '2m', target: 50  },
        { duration: '1m', target: 100 },
        { duration: '2m', target: 100 },
        { duration: '1m', target: 200 },
        { duration: '2m', target: 200 },
        { duration: '1m', target: 350 },
        { duration: '2m', target: 350 },
        { duration: '1m', target: 500 },
        { duration: '2m', target: 500 },
        { duration: '1m', target: 0   },  // recovery
    ],
    thresholds: {
        // Soft thresholds — we EXPECT some degradation under stress; the goal is
        // to identify when, not to enforce SLOs at peak.
        'http_req_failed': ['rate<0.10'],         // alert if >10% errors at any point
        'http_req_duration': ['p(95)<3000'],      // p95 < 3s even under max stress
        'transactions_latency': ['p(95)<1500'],
    },
};

export function setup() {
    return setupAuth();
}

export default function (data) {
    const headers = authHeaders(data.tokenA);

    const balance = http.get(`${BASE_URL}/api/account/balance`, {
        headers, tags: { name: 'balance' },
    });
    check(balance, { 'balance 2xx': (r) => r.status >= 200 && r.status < 300 });

    const transactions = http.get(`${BASE_URL}/api/account/transactions?size=${TRANSACTION_PAGE_SIZE}`, {
        headers, tags: { name: 'transactions' },
    });
    transactionsLatency.add(transactions.timings.duration);
    check(transactions, { 'transactions 2xx': (r) => r.status >= 200 && r.status < 300 });

    if (Math.random() < 0.2) {
        const transfer = http.post(`${BASE_URL}/api/transfer`, JSON.stringify({
            fromAccountId: FROM_ACCOUNT_ID,
            toAccountId: TO_ACCOUNT_ID,
            amount: '0.01',
        }), { headers, tags: { name: 'transfer' } });
        transferLatency.add(transfer.timings.duration);
        transferErrors.add(transfer.status < 200 || transfer.status >= 300);
    }

    sleep(0.5);
}
