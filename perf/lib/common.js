// Shared helpers for all k6 perf scripts.
//
// Set BASE_URL via environment variable; defaults to localhost.
//   k6 run -e BASE_URL=http://localhost:8080 perf/02-load.js
//
// Test users are read from env vars or fall back to seeded defaults.
// Make sure the corresponding users exist in the DB before running.

import http from 'k6/http';
import { check, fail } from 'k6';

export const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

export const TEST_USER_A = {
    username: __ENV.PERF_USER_A || 'perfuser_a',
    password: __ENV.PERF_PASS_A || 'PerfTest@1234',
};

export const TEST_USER_B = {
    username: __ENV.PERF_USER_B || 'perfuser_b',
    password: __ENV.PERF_PASS_B || 'PerfTest@1234',
};

const JSON_HEADERS = { 'Content-Type': 'application/json' };

/**
 * Register a user (idempotent: ignore 409/400 conflicts on re-runs).
 */
export function register(user) {
    const res = http.post(`${BASE_URL}/api/auth/register`, JSON.stringify(user), {
        headers: JSON_HEADERS,
        tags: { name: 'register' },
    });
    // Existing users may return 4xx — that's fine for setup.
    return res;
}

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
 * Standard setup hook: ensure both perf users exist & log them in.
 * Returns { tokenA, tokenB } for use in default function.
 */
export function setupAuth() {
    register(TEST_USER_A);
    register(TEST_USER_B);
    return {
        tokenA: login(TEST_USER_A),
        tokenB: login(TEST_USER_B),
    };
}

/**
 * Account ID lookup is not exposed by the API — transfers use the caller's own
 * account on the from-side. The to-side account ID must be known up front.
 * Override via env var if your seed data differs.
 */
export const TO_ACCOUNT_ID = parseInt(__ENV.PERF_TO_ACCOUNT_ID || '2', 10);
