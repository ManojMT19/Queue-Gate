import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  stages: [
    { duration: '10s', target: 10 },
    { duration: '15s', target: 10 },
    { duration: '10s', target: 25 },
    { duration: '15s', target: 25 },
    { duration: '10s', target: 50 },
    { duration: '20s', target: 50 },
    { duration: '10s', target: 0 },
  ],
};

export default function () {
  const userId = `load-step-${__VU}-${__ITER}-${Date.now()}`;
  const payload = JSON.stringify({ userId: userId });
  const params = {
    headers: { 'Content-Type': 'application/json' },
  };

  const joinRes = http.post('http://localhost:8080/api/queue/join', payload, params);
  check(joinRes, {
    'join status is 201': (r) => r.status === 201,
  });

  const posRes = http.get(`http://localhost:8080/api/queue/position/${userId}`);
  check(posRes, {
    'position status is 200': (r) => r.status === 200,
  });

  sleep(1);
}