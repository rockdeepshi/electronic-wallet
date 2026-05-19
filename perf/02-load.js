// Load test: ramp to 50 concurrent users and hold for 5 minutes.
//
// Goal: characterize NORMAL operating performance (latency p95/p99, throughput,
// error rate) at expected production load. Use this to set SLO baselines.
//
// Run:
//   bash scripts/seed-perf-data.sh
//   set -a && source target/perf.env && set +a
//   k6 run perf/02-load.js
//
// Tip: open Grafana on Prometheus scraping /actuator/prometheus simultaneously
// to correlate JVM/GC/DB-pool metrics with k6's client-side numbers.

import http from 'k6/http';
import { check, sleep } from 'k6';
import { Trend, Rate } from 'k6/metrics';
import { BASE_URL, setupAuth, authHeaders, FROM_ACCOUNT_ID, TO_ACCOUNT_ID, TRANSACTION_PAGE_SIZE } from './lib/common.js';

const transferLatency = new Trend('transfer_latency', true);
const transferErrors = new Rate('transfer_errors');
const balanceLatency = new Trend('balance_latency', true);
const transactionsLatency = new Trend('transactions_latency', true);

export const options = {
    stages: [
        { duration: '30s', target: 50 },  // ramp up
        { duration: '5m',  target: 50 },  // steady state
        { duration: '30s', target: 0  },  // ramp down
    ],
    thresholds: {
        // SLOs — tune these to match your business requirements.
        'http_req_failed':       ['rate<0.01'],     // <1% errors
        'http_req_duration':     ['p(95)<500', 'p(99)<1000'],
        'transfer_latency':      ['p(95)<800'],
        'balance_latency':       ['p(95)<200'],
        'transactions_latency':  ['p(95)<300'],
        'transfer_errors':       ['rate<0.01'],
    },
};

export function setup() {
    return setupAuth();
}

export default function (data) {
    // Read-heavy mix: balance + first-page transactions on every iteration,
    // with occasional transfers to invalidate the Redis-backed transaction cache.
    const headers = authHeaders(data.tokenA);

    const balance = http.get(`${BASE_URL}/api/account/balance`, {
        headers,
        tags: { name: 'balance' },
    });
    balanceLatency.add(balance.timings.duration);
    check(balance, { 'balance 200': (r) => r.status === 200 });

    const transactions = http.get(`${BASE_URL}/api/account/transactions?size=${TRANSACTION_PAGE_SIZE}`, {
        headers,
        tags: { name: 'transactions' },
    });
    transactionsLatency.add(transactions.timings.duration);
    check(transactions, {
        'transactions 200':       (r) => r.status === 200,
        'transactions < 300ms':   (r) => r.timings.duration < 300,
    });

    if (Math.random() < 0.2) {
        const transfer = http.post(`${BASE_URL}/api/transfer`, JSON.stringify({
            fromAccountId: FROM_ACCOUNT_ID,
            toAccountId: TO_ACCOUNT_ID,
            amount: '1.00',
        }), { headers, tags: { name: 'transfer' } });

        transferLatency.add(transfer.timings.duration);
        transferErrors.add(transfer.status < 200 || transfer.status >= 300);

        check(transfer, {
            'transfer 2xx':       (r) => r.status >= 200 && r.status < 300,
            'transfer < 800ms':   (r) => r.timings.duration < 800,
        });
    }

    sleep(1);
}
