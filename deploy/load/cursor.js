import http from 'k6/http';
import { check } from 'k6';

export const options = {
  scenarios: {
    read: {
      executor: 'per-vu-iterations',
      vus: Number(__ENV.CURSOR_VUS || 40),
      iterations: Number(__ENV.CURSOR_ITERATIONS || 50),
      maxDuration: '3m',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.001'],
    checks: ['rate>0.999'],
  },
};

export default function () {
  const response = http.get(`${__ENV.BASE_URL}/api/open/products/search/cursor?pageSize=10`);
  let body = null;
  try {
    body = response.json();
  } catch (error) {
    body = null;
  }
  check(response, {
    'cursor search succeeds': () => response.status === 200
      && body
      && body.code === 'SUCCESS'
      && body.data
      && Array.isArray(body.data.records)
      && body.data.records.length === 10,
  });
}
