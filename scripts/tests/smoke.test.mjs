import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { createServer } from 'node:http';
import { once } from 'node:events';
import { fileURLToPath } from 'node:url';
import test from 'node:test';

const script = fileURLToPath(new URL('../smoke.mjs', import.meta.url));
const secret = 'response-secret-that-must-never-be-logged';
const adminToken = 'admin-token-secret';
const operatorToken = 'operator-token-secret';
const ok = (data) => ({ code: 200, data, message: secret });
const page = (records = []) => ({ records, current: '1', size: '100', total: String(records.length) });

function cli(args = [], env = {}) {
  return new Promise((resolve, reject) => {
    const child = spawn(process.execPath, [script, ...args], {
      env: { ...process.env, OPENWATER_BASE_URL: '', SMOKE_ADMIN_USERNAME: '', SMOKE_OPERATOR_USERNAME: '',
        SMOKE_ADMIN_PASSWORD: '', SMOKE_OPERATOR_PASSWORD: '', ...env },
      stdio: ['ignore', 'pipe', 'pipe'],
    });
    let stdout = '';
    let stderr = '';
    const watchdog = setTimeout(() => { child.kill(); reject(new Error('smoke subprocess exceeded test deadline')); }, 12000);
    child.stdout.setEncoding('utf8').on('data', (s) => { stdout += s; });
    child.stderr.setEncoding('utf8').on('data', (s) => { stderr += s; });
    child.on('error', (error) => { clearTimeout(watchdog); reject(error); });
    child.on('close', (code) => { clearTimeout(watchdog); resolve({ code, stdout, stderr, output: stdout + stderr }); });
  });
}

// The HTTP double implements the inspected OpenWater controllers, including query-string
// payment actions, string Long IDs, Boolean price-save responses and DATE billMonth.
// Every assertion drives the real executable through fetch, never a duplicate smoke implementation.
async function fixture(t, options = {}) {
  const requests = [];
  const state = { customer: null, meters: [], meterReads: [], bills: [], payments: [], reconciles: [], iccard: null,
    tiers: options.noTiers ? [] : [
    { id: '1', tierName: 'seed', minTon: 0, maxTon: 180, pricePerTon: '2.8000', companyCode: null, status: 1 },
  ] };
  let sequence = 9007199254741000n;
  const id = () => String(++sequence);
  const reply = (res, data, status = 200) => {
    res.writeHead(status, { 'content-type': 'application/json' });
    res.end(JSON.stringify(data));
  };
  const server = createServer(async (req, res) => {
    try {
      const url = new URL(req.url, 'http://localhost');
      let raw = '';
      for await (const chunk of req) raw += chunk;
      const body = raw ? JSON.parse(raw) : undefined;
      const entry = { method: req.method, path: url.pathname, query: Object.fromEntries(url.searchParams), body, auth: req.headers.authorization };
      requests.push(entry);
      if (options.intercept && await options.intercept({ req, res, entry, state, reply, ok })) return;
      const path = url.pathname;
      if (path === '/actuator/health') return reply(res, { status: options.unhealthy ? 'DOWN' : 'UP' });
      if (path === '/api/system/auth/login') {
        const admin = body.username === (options.adminUsername || 'admin');
        assert.equal(body.password, admin ? (options.adminPassword || 'admin123') : (options.operatorPassword || '123456'));
        return reply(res, ok({ accessToken: admin ? adminToken : operatorToken }));
      }
      if (!entry.auth) return reply(res, { code: 401, message: secret }, options.businessAuth ? 200 : 401);
      if (entry.auth === `Bearer ${operatorToken}`) {
        if (options.allowOperatorWrite && req.method === 'POST') {
          if (path === '/api/metering/meter/submit') state.meterReads.push({ ...body, id: id() });
          return reply(res, ok({}));
        }
        return reply(res, { code: 403, message: secret }, options.businessAuth ? 200 : 403);
      }
      assert.equal(entry.auth, `Bearer ${adminToken}`);
      if (path.startsWith('/api/asset/customer/profile/')) {
        assert.equal(path.split('/').at(-1), state.customer.id);
        return reply(res, ok({ customer: state.customer, meters: state.meters, meterReads: state.meterReads,
          bills: state.bills, payments: state.payments, applies: [], changes: [], icCards: [], icTrans: [] }));
      }
      if (req.method === 'GET') {
        const pages = {
          '/api/asset/customer/page': state.customer ? [state.customer] : [], '/api/asset/meter/page': state.meters,
          '/api/metering/meter/page': state.meterReads, '/api/billing/page': state.bills,
          '/api/payment/page': state.payments, '/api/payment/reconcile/page': state.reconciles,
          '/api/payment/iccard/page': state.iccard ? [state.iccard] : [],
        };
        if (path in pages) return reply(res, ok(page(pages[path])));
        if (path === '/api/metering/price-tier/list') return reply(res, ok(state.tiers));
        if (path === '/api/report/monthly') {
          assert.match(entry.query.year, /^\d{4}$/);
          return reply(res, ok({ year: Number(entry.query.year), rows: [], summary: {} }));
        }
      }
      if (path === '/api/asset/customer/save') {
        assert.equal(state.customer, null);
        assert.ok(body.customerNo.length <= 32);
        state.customer = { ...body, id: id(), status: 0 };
        return reply(res, ok(state.customer));
      }
      if (path === '/api/asset/meter/save') {
        assert.equal(body.customerNo, state.customer.customerNo);
        state.meters.push({ ...body, id: id(), status: 0 });
        return reply(res, ok(state.meters.at(-1)));
      }
      if (path === '/api/metering/price-tier/save') {
        assert.equal(body.id, undefined, 'never edit a seed price');
        assert.ok(body.companyCode, 'fallback price must have isolated scope');
        state.tiers.push({ ...body, id: id() });
        return reply(res, ok(true));
      }
      if (path === '/api/metering/meter/submit') {
        assert.equal(body.customerNo, state.customer.customerNo);
        assert.equal(body.meterNo, state.meters[0].meterNo);
        assert.match(body.readTime, /^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d$/);
        let record = state.meterReads.find((r) => r.readTime === body.readTime);
        if (!record) {
          record = { ...body, id: id(), usageAmount: Number(body.currentRead) - Number(body.lastRead), status: 0 };
          state.meterReads.push(record);
        }
        return reply(res, ok(record));
      }
      if (path === '/api/billing/generate') {
        assert.equal(state.meterReads.length, 1);
        assert.equal(body.customerNo, state.customer.customerNo);
        assert.equal(body.usageAmount, state.meterReads[0].usageAmount);
        assert.equal(body.waterFee, undefined, 'exercise server-side pricing');
        assert.match(body.billMonth, /^\d{4}-\d\d-01$/);
        let bill = state.bills.find((b) => b.billMonth === body.billMonth);
        if (!bill) {
          bill = { ...body, id: id(), waterFee: '28.00', totalAmount: '28.00', paidAmount: '0.00', status: 0 };
          state.bills.push(bill);
        }
        return reply(res, ok(bill));
      }
      if (path === '/api/payment/create') {
        assert.equal(body.customerNo, state.customer.customerNo);
        assert.equal(body.billNo, state.bills[0].billNo);
        assert.equal(body.payChannel, 'counter');
        let payment = state.payments.find((p) => p.paymentNo === body.paymentNo);
        if (!payment) {
          payment = { ...body, id: id(), payStatus: 0 };
          state.payments.push(payment);
        }
        return reply(res, ok(payment));
      }
      const bill = state.bills[0];
      const payment = state.payments.find((p) => p.paymentNo === entry.query.paymentNo);
      if (path === '/api/payment/success') {
        assert.equal(body, undefined, 'confirmation uses query parameters');
        assert.ok(payment);
        const { tradeNo } = entry.query;
        assert.ok(tradeNo);
        if ((payment.payStatus === 2 && payment.tradeNo !== tradeNo) || payment.payStatus === 4) {
          return reply(res, { code: 1301, message: secret });
        }
        if (payment.payStatus !== 2 || options.doubleCredit) {
          payment.payStatus = 2;
          payment.tradeNo = tradeNo;
          bill.paidAmount = (Number(bill.paidAmount) + Number(payment.payAmount)).toFixed(2);
          bill.status = Number(bill.paidAmount) >= Number(bill.totalAmount) ? 1 : 0;
          if (options.earlyPaid) bill.status = 1;
        }
        return reply(res, ok(payment));
      }
      if (path === '/api/billing/settle') {
        assert.equal(body, undefined);
        assert.equal(entry.query.billNo, bill.billNo);
        assert.ok(Number(entry.query.paidAmount) > 0);
        return reply(res, { code: 1501, message: secret });
      }
      if (path === '/api/payment/refund') {
        assert.equal(body, undefined, 'refund uses query parameters');
        assert.ok(payment);
        if (payment.payStatus !== 4) {
          const amount = entry.query.amount === undefined ? Number(payment.payAmount) : Number(entry.query.amount);
          if (amount > Number(payment.payAmount) || amount <= 0) return reply(res, { code: 1301, message: secret });
          payment.payStatus = 4;
          bill.paidAmount = options.eraseOtherPayment ? '0.00' : (Number(bill.paidAmount) - amount).toFixed(2);
          bill.status = Number(bill.paidAmount) > 0 ? 2 : 0;
        }
        return reply(res, ok(payment));
      }
      if (path === '/api/payment/reconcile/run') {
        assert.ok(Array.isArray(body) && body.length === 1, 'never trigger global automatic reconciliation');
        assert.equal(body[0].billNo, bill.billNo);
        assert.equal(body[0].customerNo, state.customer.customerNo);
        assert.equal(Number(body[0].billAmount), Number(bill.totalAmount));
        assert.equal(Number(body[0].paidAmount), Number(bill.paidAmount));
        let record = state.reconciles[0];
        if (!record) { record = { id: id() }; state.reconciles.push(record); }
        Object.assign(record, body[0], { diffAmount: (Number(body[0].paidAmount) - Number(body[0].billAmount)).toFixed(2),
          status: Number(body[0].paidAmount) === Number(body[0].billAmount) ? 1 : 2, batchNo: 'mock-batch' });
        return reply(res, ok([record]));
      }
      if (path === '/api/payment/iccard/open') {
        assert.equal(body.customerNo, state.customer.customerNo, 'IC card must scope to the isolated customer');
        assert.ok(body.cardNo.length <= 32, 'IC card number must fit VARCHAR(32)');
        if (state.iccard) return reply(res, { code: 1401, message: secret });
        state.iccard = { ...body, id: id(), balance: '0.00', totalRecharge: '0.00', status: 0 };
        return reply(res, ok(state.iccard));
      }
      const card = state.iccard;
      if (path === '/api/payment/iccard/recharge' || path === '/api/payment/iccard/consume') {
        assert.equal(entry.query.cardNo, card?.cardNo);
        const amount = Number(entry.query.amount);
        if (!(amount > 0)) return reply(res, { code: 1401, message: secret });
        if (card.status !== 0) return reply(res, { code: 1401, message: secret });
        if (path === '/api/payment/iccard/consume' && Number(card.balance) < amount) return reply(res, { code: 1401, message: secret });
        const balance = (Number(card.balance) + (path === '/api/payment/iccard/recharge' ? amount : -amount)).toFixed(2);
        card.balance = balance;
        if (path === '/api/payment/iccard/recharge') card.totalRecharge = (Number(card.totalRecharge) + amount).toFixed(2);
        return reply(res, ok(card));
      }
      if (path === '/api/payment/iccard/report-loss') {
        assert.equal(entry.query.cardNo, card?.cardNo);
        card.status = 1;
        return reply(res, ok(card));
      }
      throw new Error(`unexpected mock route: ${req.method} ${path}`);
    } catch (error) {
      state.mockError = error;
      reply(res, { code: 500, message: secret }, 500);
    }
  });
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  t.after(() => new Promise((resolve) => { server.close(resolve); server.closeAllConnections(); }));
  return { url: `http://127.0.0.1:${server.address().port}`, requests, state };
}

function noSecrets(result) {
  for (const value of [secret, adminToken, operatorToken, 'admin123', '123456', 'custom-admin-password', 'custom-operator-password']) {
    assert.ok(!result.output.includes(value), `output exposed ${value}`);
  }
}

function assertSuccess(result, state) {
  assert.ifError(state.mockError);
  assert.equal(result.code, 0, result.output);
  noSecrets(result);
}

test('help documents opt-in writes, environment and retained disposable data without making requests', async () => {
  const result = await cli(['--help']);
  assert.equal(result.code, 0, result.output);
  for (const text of ['--allow-writes', '--base-url', '--timeout-ms', 'OPENWATER_BASE_URL', 'SMOKE_ADMIN_PASSWORD', 'SMOKE_OPERATOR_PASSWORD', 'volume']) assert.ok(result.output.includes(text), text);
  noSecrets(result);
});

test('read-only default hits health and every business read, with login as its only POST', async (t) => {
  const { url, requests, state } = await fixture(t);
  const result = await cli(['--base-url', `${url}/`]);
  assertSuccess(result, state);
  const expected = ['/actuator/health', '/api/asset/customer/page', '/api/asset/meter/page', '/api/metering/meter/page',
    '/api/billing/page', '/api/payment/page', '/api/payment/reconcile/page', '/api/report/monthly'];
  for (const path of expected) assert.ok(requests.some((r) => r.path === path), path);
  assert.ok(requests.filter((r) => r.method !== 'GET').every((r) => r.path === '/api/system/auth/login'));
  assert.equal(state.customer, null);
});

test('environment URL and credentials work and explicit URL takes precedence', async (t) => {
  const { url, state } = await fixture(t, { adminUsername: 'smoke-admin', adminPassword: 'custom-admin-password', operatorPassword: 'custom-operator-password' });
  const env = { OPENWATER_BASE_URL: url, SMOKE_ADMIN_USERNAME: 'smoke-admin', SMOKE_ADMIN_PASSWORD: 'custom-admin-password', SMOKE_OPERATOR_PASSWORD: 'custom-operator-password' };
  assertSuccess(await cli([], env), state);
  assertSuccess(await cli(['--base-url', url], { ...env, OPENWATER_BASE_URL: 'http://127.0.0.1:1' }), state);
});

test('HTTP 200 authentication and permission error envelopes count as 401 and 403', async (t) => {
  const { url, state } = await fixture(t, { businessAuth: true });
  assertSuccess(await cli(['--base-url', url]), state);
});

for (const args of [
  ['--base-url', 'ftp://localhost'], ['--base-url', 'http://user:password@localhost'],
  ['--base-url', 'not-a-url'], ['--base-url'], ['--unknown'], ['--allow-writes=false'],
  ['--timeout-ms', '0'], ['--timeout-ms', 'NaN'], ['--base-url', 'http://localhost?token=secret'],
]) {
  test(`invalid CLI fails closed: ${args[0]} ${args[1] || ''}`, async () => {
    const result = await cli(args);
    assert.equal(result.code, 1, result.output);
    assert.match(result.output, /FAIL/);
    assert.ok(!result.output.includes('password@'));
  });
}

for (const [name, intercept] of [
  ['business 401 on authenticated read', ({ entry, res, reply }) => entry.path === '/api/asset/customer/page' && (reply(res, { code: 401, message: secret }), true)],
  ['HTTP 403 on authenticated read', ({ entry, res }) => { if (entry.path !== '/api/asset/customer/page') return false; res.writeHead(403); res.end(secret); return true; }],
  ['wrong 401 instead of operator 403', ({ entry, res, reply }) => entry.auth === `Bearer ${operatorToken}` && (reply(res, { code: 401, message: secret }, 401), true)],
  ['server 500 is not an expected denial', ({ entry, res, reply }) => entry.auth === `Bearer ${operatorToken}` && (reply(res, { code: 403, message: secret }, 500), true)],
  ['missing accessToken', ({ entry, res, reply }) => entry.path.endsWith('/login') && (reply(res, ok({ token: secret })), true)],
  ['malformed JSON', ({ entry, res }) => { if (entry.path !== '/api/asset/customer/page') return false; res.end(secret); return true; }],
  ['malformed page data', ({ entry, res, reply }) => entry.path === '/api/asset/customer/page' && (reply(res, ok({ records: null })), true)],
  ['redirect', ({ entry, res }) => { if (entry.path !== '/actuator/health') return false; res.writeHead(302, { location: '/redirect-target' }); res.end(); return true; }],
]) {
  test(`fails nonzero without secret output for ${name}`, async (t) => {
    const { url, requests } = await fixture(t, { intercept });
    const result = await cli(['--base-url', url]);
    assert.equal(result.code, 1, result.output);
    assert.match(result.output, /FAIL/);
    assert.ok(!requests.some((r) => r.path === '/redirect-target'));
    noSecrets(result);
  });
}

test('health DOWN fails before login', async (t) => {
  const { url, requests } = await fixture(t, { unhealthy: true });
  const result = await cli(['--base-url', url]);
  assert.equal(result.code, 1);
  assert.equal(requests.length, 1);
});

for (const delayedBody of [false, true]) {
  test(`request timeout covers ${delayedBody ? 'response body' : 'response headers'}`, async (t) => {
    const { url } = await fixture(t, { intercept: ({ res }) => {
      if (delayedBody) { res.writeHead(200, { 'content-type': 'application/json' }); res.write('{"status":'); }
      return true;
    } });
    const start = Date.now();
    const result = await cli(['--base-url', url, '--timeout-ms', '150']);
    assert.equal(result.code, 1);
    assert.match(result.output, /timeout/i);
    assert.ok(Date.now() - start < 5000);
    noSecrets(result);
  });
}

test('transport refusal exits 1 without hiding a failed request', async (t) => {
  const server = createServer();
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  const port = server.address().port;
  await new Promise((resolve) => server.close(resolve));
  const result = await cli(['--base-url', `http://127.0.0.1:${port}`]);
  assert.equal(result.code, 1);
  assert.match(result.output, /FAIL.*health/i);
  noSecrets(result);
});

test('opt-in creates isolated chain, verifies retries, two payments, rollback and scoped reconciliation', async (t) => {
  const { url, requests, state } = await fixture(t);
  const result = await cli(['--base-url', url, '--allow-writes']);
  assertSuccess(result, state);
  assert.equal(state.meters.length, 1);
  assert.equal(state.meterReads.length, 1);
  assert.equal(state.bills.length, 1);
  assert.equal(state.payments.length, 2);
  assert.ok(state.payments.every((p) => p.payStatus === 4));
  assert.equal(Number(state.bills[0].paidAmount), 0);
  assert.equal(state.bills[0].status, 0);
  assert.equal(state.reconciles.length, 1);
  assert.equal(state.reconciles[0].status, 2);
  assert.equal(Number(state.reconciles[0].diffAmount), -28);
  assert.ok(requests.filter((r) => r.path.endsWith('/reconcile/run')).length >= 3);
  assert.ok(requests.some((r) => r.path.endsWith('/refund') && r.query.amount === undefined));
  assert.ok(requests.some((r) => r.path.endsWith('/settle') && r.auth === `Bearer ${operatorToken}`));
  assert.ok(requests.some((r) => r.path.endsWith('/success') && r.auth === `Bearer ${operatorToken}`));
  assert.ok(!requests.some((r) => r.method === 'DELETE' || /delete|rollback/.test(r.path)));
  assert.ok(!requests.some((r) => r.path.endsWith('/price-tier/save')));
  assert.match(result.output, /RETAINED.*SMK-/);
  assert.match(result.output, /volume/);
});

test('missing suitable price creates only new scoped price and reruns use unique business keys', async (t) => {
  const prefixes = [];
  for (let run = 0; run < 2; run++) {
    const { url, state, requests } = await fixture(t, { noTiers: true });
    assertSuccess(await cli(['--base-url', url, '--allow-writes']), state);
    prefixes.push(state.customer.customerNo);
    const saved = requests.find((r) => r.path.endsWith('/price-tier/save')).body;
    assert.equal(saved.id, undefined);
    assert.equal(saved.companyCode, state.customer.companyCode);
  }
  assert.notEqual(prefixes[0], prefixes[1]);
});

for (const [name, flag] of [
  ['duplicate confirmation double-credit', 'doubleCredit'], ['premature paid status on partial settlement', 'earlyPaid'],
  ['refund wiping another payment', 'eraseOtherPayment'], ['operator write accepted', 'allowOperatorWrite'],
]) {
  test(`actual smoke catches ${name} and reports retained prefix on failure`, async (t) => {
    const { url, state } = await fixture(t, { [flag]: true });
    const result = await cli(['--base-url', url, '--allow-writes']);
    assert.ifError(state.mockError);
    assert.equal(result.code, 1, result.output);
    assert.match(result.output, /FAIL/);
    assert.match(result.output, /RETAINED.*SMK-/);
    noSecrets(result);
  });
}
