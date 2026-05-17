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
import { BASE_URL, setupAuth, authHeaders, FROM_ACCOUNT_ID, TO_ACCOUNT_ID } from './lib/common.js';

const transferLatency = new Trend('transfer_latency', true);
const transferErrors = new Rate('transfer_errors');
const balanceLatency = new Trend('balance_latency', true);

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
        'transfer_errors':       ['rate<0.01'],
    },
};

export function setup() {
    return setupAuth();
}

export default function (data) {
    // 80% reads (balance) / 20% writes (transfer) — typical wallet read-heavy mix.
    // Adjust ratio if your traffic pattern differs.
    const headers = authHeaders(data.tokenA);

    const balance = http.get(`${BASE_URL}/api/account/balance`, {
        headers,
        tags: { name: 'balance' },
    });
    balanceLatency.add(balance.timings.duration);
    check(balance, { 'balance 200': (r) => r.status === 200 });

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
