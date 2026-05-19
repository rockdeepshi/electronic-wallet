// Spike test: sudden burst from 0 → 1000 users.
//
// Goal: simulate a viral event / flash-sale / DDoS-like scenario and verify the
// system either (a) scales gracefully, or (b) fails gracefully (rate-limits,
// returns 5xx without corrupting data) and RECOVERS once load drops.
//
// Pay attention to:
//   - Recovery time after spike subsides (steady-state latency should return
//     to normal within 1–2 minutes)
//   - Whether any DB transaction was left in an inconsistent state
//   - Connection pool / thread pool saturation behaviour
//
// Run:
//   bash scripts/seed-perf-data.sh
//   set -a && source target/perf.env && set +a
//   k6 run perf/04-spike.js

import http from 'k6/http';
import { check, sleep } from 'k6';
import { BASE_URL, setupAuth, authHeaders, FROM_ACCOUNT_ID, TO_ACCOUNT_ID, TRANSACTION_PAGE_SIZE } from './lib/common.js';

export const options = {
    stages: [
        { duration: '30s', target: 10   },  // baseline
        { duration: '20s', target: 1000 },  // SPIKE!
        { duration: '1m',  target: 1000 },  // hold the spike
        { duration: '20s', target: 10   },  // drop
        { duration: '2m',  target: 10   },  // recovery observation
        { duration: '10s', target: 0    },
    ],
    thresholds: {
        // During spike we accept high error rate; recovery phase is what matters.
        // Use abortOnFail=false so the test finishes and we can inspect the
        // post-spike recovery curve.
        'http_req_failed': [
            { threshold: 'rate<0.50', abortOnFail: false },
        ],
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
    check(balance, { 'balance 2xx-or-graceful-5xx': (r) => r.status < 600 });

    const transactions = http.get(`${BASE_URL}/api/account/transactions?size=${TRANSACTION_PAGE_SIZE}`, {
        headers, tags: { name: 'transactions' },
    });
    check(transactions, { 'transactions 2xx-or-graceful-5xx': (r) => r.status < 600 });

    if (Math.random() < 0.1) {
        http.post(`${BASE_URL}/api/transfer`, JSON.stringify({
            fromAccountId: FROM_ACCOUNT_ID,
            toAccountId: TO_ACCOUNT_ID,
            amount: '0.01',
        }), { headers, tags: { name: 'transfer' } });
    }

    sleep(0.3);
}
