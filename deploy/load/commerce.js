import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';
import { SharedArray } from 'k6/data';
import exec from 'k6/execution';

const users = new SharedArray('load users', () => JSON.parse(open(__ENV.FIXTURE)).users);
const skuId = JSON.parse(open(__ENV.FIXTURE)).skuId;
const runId = __ENV.RUN_ID;
const baseUrl = __ENV.BASE_URL;
const stages = JSON.parse(__ENV.STAGES);
const authEnabled = __ENV.ENABLE_AUTH === 'true';
const ordersCreated = new Counter('orders_created');
const ordersPaid = new Counter('orders_paid');
const commerceFailures = new Counter('commerce_failures');
const authRateLimited = new Counter('auth_rate_limited');
const authUnexpected = new Counter('auth_unexpected');
const orderCreateErrors = new Counter('order_create_errors');
const missingUser = new Counter('missing_user');
const searchDuration = new Trend('search_duration', true);
const orderCreateDuration = new Trend('order_create_duration', true);
const paymentDuration = new Trend('payment_duration', true);
let createErrorLogged = false;
let missingUserLogged = false;

const scenarios = {
  commerce: {
    executor: 'ramping-arrival-rate',
    startRate: 0,
    timeUnit: '1s',
    preAllocatedVUs: Number(__ENV.PRE_ALLOCATED_VUS),
    maxVUs: Number(__ENV.MAX_VUS),
    stages,
    gracefulStop: '10s',
    exec: 'commerce',
  },
};
if (authEnabled) {
  scenarios.auth = {
    executor: 'constant-arrival-rate',
    rate: 10,
    timeUnit: '1s',
    duration: '10s',
    preAllocatedVUs: 5,
    maxVUs: 10,
    startTime: '10s',
    exec: 'auth',
  };
}

export const options = {
  scenarios,
  thresholds: {
    http_reqs: ['rate<=105'],
    dropped_iterations: ['count==0'],
    'http_req_failed{scenario:commerce}': ['rate<0.01'],
    'checks{scenario:commerce}': ['rate>0.99'],
    orders_paid: ['count>0'],
    missing_user: ['count==0'],
    ...(authEnabled ? {
      auth_rate_limited: ['count>0'],
      auth_unexpected: ['count==0'],
    } : {}),
  },
};

function body(response) {
  try {
    return response.json();
  } catch (error) {
    return null;
  }
}

function successful(response) {
  const data = body(response);
  return response.status === 200 && data && data.code === 'SUCCESS' ? data.data : null;
}

function headers(token) {
  return {
    'Content-Type': 'application/json',
    Authorization: `Bearer ${token}`,
  };
}

function pause() {
  sleep(0.5 + Math.random() * 1.5);
}

export function commerce() {
  const user = users[exec.vu.idInTest - 1];
  if (!user) {
    missingUser.add(1);
    if (!missingUserLogged) {
      missingUserLogged = true;
      console.error(`invalid user mapping: idInTest=${exec.vu.idInTest}, idInScenario=${exec.vu.idInTest}, vu=${__VU}`);
    }
    pause();
    return;
  }
  const searchResponse = http.get(`${baseUrl}/api/open/products/search?keyword=${encodeURIComponent('华为')}&pageNum=1&pageSize=1`, {
    tags: { operation: 'search' },
  });
  searchDuration.add(searchResponse.timings.duration);
  const searchData = successful(searchResponse);
  const searchOk = check(searchData, {
    'search returns a product': data => data && data.records && data.records.length > 0,
  });
  const promotionResponse = http.get(`${baseUrl}/api/open/promotions/current`, {
    tags: { operation: 'promotion' },
  });
  const promotionData = successful(promotionResponse);
  const promotionOk = check(promotionData, {
    'promotion returns three products': data => data && data.products && data.products.length === 3,
  });
  if (!searchOk || !promotionOk) {
    commerceFailures.add(1);
    pause();
    return;
  }

  const cartResponse = http.post(`${baseUrl}/api/cart/items`, JSON.stringify({ skuId, quantity: 1 }), {
    headers: headers(user.token),
    tags: { operation: 'cart_add' },
  });
  if (!successful(cartResponse)) {
    commerceFailures.add(1);
    pause();
    return;
  }

  const requestNo = `${runId}-${exec.vu.idInTest}-${__ITER}`;
  const createResponse = http.post(`${baseUrl}/api/orders`, JSON.stringify({
    addressId: user.addressId,
    requestNo,
  }), {
    headers: headers(user.token),
    tags: { operation: 'order_create' },
  });
  orderCreateDuration.add(createResponse.timings.duration);
  const order = successful(createResponse);
  if (!check(order, {
    'order is pending payment': data => data && data.id && data.status === 'PENDING_PAYMENT',
  })) {
    const errorBody = body(createResponse);
    orderCreateErrors.add(1, {
      httpStatus: String(createResponse.status),
      errorCode: errorBody && errorBody.code ? errorBody.code : 'INVALID_RESPONSE',
    });
    if (!createErrorLogged) {
      createErrorLogged = true;
      console.error(`create order failed: status=${createResponse.status}, body=${createResponse.body}`);
    }
    commerceFailures.add(1);
    pause();
    return;
  }
  ordersCreated.add(1);

  const paymentResponse = http.post(`${baseUrl}/api/orders/${order.id}/pay`, JSON.stringify({
    requestNo: `${requestNo}-pay`,
  }), {
    headers: headers(user.token),
    tags: { operation: 'payment' },
  });
  paymentDuration.add(paymentResponse.timings.duration);
  const paid = successful(paymentResponse);
  if (!check(paid, {
    'order is paid': data => data && data.status === 'PAID',
  })) {
    commerceFailures.add(1);
    pause();
    return;
  }
  ordersPaid.add(1);
  pause();
}

export function auth() {
  const user = users[exec.vu.idInTest - 1];
  const response = http.post(`${baseUrl}/api/member/auth/login`, JSON.stringify({
    account: user.username,
    password: 'LoadTest@123456',
  }), {
    headers: { 'Content-Type': 'application/json' },
    tags: { operation: 'member_login', scenario: 'auth' },
  });
  if (response.status === 429) {
    authRateLimited.add(1);
  } else if (response.status !== 200 || !successful(response)) {
    authUnexpected.add(1);
  }
  sleep(0.1 + Math.random() * 0.2);
}
