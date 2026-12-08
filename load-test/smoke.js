import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: 2,
  duration: '10s',
};

export default function () {
  const userId = `load-smoke-${__VU}-${__ITER}`;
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