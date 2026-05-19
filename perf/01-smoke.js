// Smoke test: 1 VU for 1 minute.
//
// Goal: prove the script + environment + auth wiring works end-to-end.
// Should run in seconds with zero errors. If this fails, fix it before
// running any heavier scenario.
//
// Run:
//   bash scripts/seed-perf-data.sh
//   set -a && source target/perf.env && set +a
//   k6 run perf/01-smoke.js

import http from 'k6/http';
import { check, sleep } from 'k6';
import { BASE_URL, setupAuth, authHeaders, FROM_ACCOUNT_ID, TO_ACCOUNT_ID, TRANSACTION_PAGE_SIZE } from './lib/common.js';

export const options = {
    vus: 1,
    duration: '1m',
    thresholds: {
        http_req_failed: ['rate<0.01'],
        http_req_duration: ['p(95)<500'],
    },
};

export function setup() {
    return setupAuth();
}

export default function (data) {
    const headers = authHeaders(data.tokenA);

    const balance = http.get(`${BASE_URL}/api/account/balance`, {
        headers,
        tags: { name: 'balance' },
    });
    check(balance, { 'balance 200': (r) => r.status === 200 });

    const transactions = http.get(`${BASE_URL}/api/account/transactions?size=${TRANSACTION_PAGE_SIZE}`, {
        headers,
        tags: { name: 'transactions' },
    });
    check(transactions, { 'transactions 200': (r) => r.status === 200 });

    const transfer = http.post(`${BASE_URL}/api/transfer`, JSON.stringify({
        fromAccountId: FROM_ACCOUNT_ID,
        toAccountId: TO_ACCOUNT_ID,
        amount: '1.00',
    }), { headers, tags: { name: 'transfer' } });
    check(transfer, { 'transfer 2xx': (r) => r.status >= 200 && r.status < 300 });

    sleep(1);
}
