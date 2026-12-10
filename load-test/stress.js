import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  stages: [
    { duration: '10s', target: 50 },
    { duration: '15s', target: 50 },
    { duration: '10s', target: 100 },
    { duration: '15s', target: 100 },
    { duration: '10s', target: 200 },
    { duration: '20s', target: 200 },
    { duration: '10s', target: 0 },
  ],
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<200'],
  },
};

export default function () {
  const userId = `load-stress-${__VU}-${__ITER}-${Date.now()}`;
  const payload = JSON.stringify({ userId: userId });
  const params = {
    headers: { 'Content-Type': 'application/json' },
  };

  const joinRes = http.post('http://localhost:8080/api/queue/join', payload, params);
  check(joinRes, {
    'join status is 201': (r) => r.status === 201,
  });

  // ONLY CHANGE: group all dynamic userIds under one metric tag
  const posRes = http.get(`http://localhost:8080/api/queue/position/${userId}`, {
    tags: { name: 'GET /api/queue/position/{userId}' },
  });
  check(posRes, {
    'position status is 200': (r) => r.status === 200,
  });

  sleep(0.5);
}