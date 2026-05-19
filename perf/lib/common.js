// Shared helpers for all k6 perf scripts.
//
// Prepare users, balances, and account ids before running k6:
//   bash scripts/seed-perf-data.sh
//   set -a && source target/perf.env && set +a
//   k6 run perf/02-load.js

import http from 'k6/http';
import { check, fail } from 'k6';

function requiredEnv(name) {
    const value = __ENV[name];
    if (!value) {
        throw new Error(`${name} is required. Run: bash scripts/seed-perf-data.sh && source target/perf.env`);
    }
    return value;
}

function requiredIntEnv(name) {
    const value = parseInt(requiredEnv(name), 10);
    if (Number.isNaN(value)) {
        throw new Error(`${name} must be an integer`);
    }
    return value;
}

function optionalPositiveIntEnv(name, fallback) {
    const raw = __ENV[name];
    if (!raw) {
        return fallback;
    }
    const value = parseInt(raw, 10);
    if (Number.isNaN(value) || value < 1) {
        throw new Error(`${name} must be a positive integer`);
    }
    return value;
}

export const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

export const TEST_USER_A = {
    username: __ENV.PERF_USER_A || 'perfuser_a',
    password: __ENV.PERF_PASS_A || 'PerfTest@1234',
};

export const TEST_USER_B = {
    username: __ENV.PERF_USER_B || 'perfuser_b',
    password: __ENV.PERF_PASS_B || 'PerfTest@1234',
};

export const FROM_ACCOUNT_ID = requiredIntEnv('PERF_FROM_ACCOUNT_ID');
export const TO_ACCOUNT_ID = requiredIntEnv('PERF_TO_ACCOUNT_ID');
export const TRANSACTION_PAGE_SIZE = optionalPositiveIntEnv('PERF_TX_PAGE_SIZE', 20);

const JSON_HEADERS = { 'Content-Type': 'application/json' };

/**
 * Login and return JWT token. Aborts the test if login fails.
 */
export function login(user) {
    const res = http.post(`${BASE_URL}/api/auth/login`, JSON.stringify(user), {
        headers: JSON_HEADERS,
        tags: { name: 'login' },
    });
    const ok = check(res, { 'login 200': (r) => r.status === 200 });
    if (!ok) {
        fail(`login failed for ${user.username}: status=${res.status} body=${res.body}`);
    }
    return res.json('token');
}

export function authHeaders(token) {
    return {
        'Content-Type': 'application/json',
        'Authorization': `Bearer ${token}`,
    };
}

/**
 * Standard setup hook: perf data must already be seeded; k6 only logs in.
 * Returns { tokenA, tokenB } for use in default function.
 */
export function setupAuth() {
    return {
        tokenA: login(TEST_USER_A),
        tokenB: login(TEST_USER_B),
    };
}
