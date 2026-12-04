#!/usr/bin/env node
/**
 * OpenWater HTTP smoke, Node >=22, no dependencies or .env loading.
 * Default: business reads plus two logins and read-only authorization probes.
 * --allow-writes creates retained test records; run CI against disposable volumes.
 * There is deliberately no cleanup: never delete demo data or modify seed prices.
 * Contracts: openwater-server controllers/DTOs and openwater-web/src/api.
 */
import { randomUUID } from 'node:crypto';
import { isDeepStrictEqual } from 'node:util';

const HELP = `Usage: node scripts/smoke.mjs [--base-url URL] [--allow-writes] [--timeout-ms N]

Requires Node >=22. Default mode performs business reads, login, and permission probes.
  --base-url URL   HTTP(S) deployment origin, default OPENWATER_BASE_URL or http://127.0.0.1:8088
                  No embedded credentials, path, query string, or fragment.
  --allow-writes   Create isolated customer/meter/reading/bill/payment/reconciliation test data.
                  Test data is RETAINED, including on failure. Use a disposable CI volume;
                  destroy that entire environment/volume manually after acceptance.
  --timeout-ms N   Per-request timeout, including response body (default 10000, max 120000).
  --help          Show help without connecting.

Environment (never loaded from .env):
  OPENWATER_BASE_URL
  SMOKE_ADMIN_USERNAME (default admin), SMOKE_ADMIN_PASSWORD
  SMOKE_OPERATOR_USERNAME (default operator), SMOKE_OPERATOR_PASSWORD
Unset/empty passwords use the demonstration credentials; override for other deployments.
Logs contain steps/status only, never passwords, tokens, or raw server responses.
Writes use unique SMK- business prefixes. No automatic cleanup, global reconciliation,
real payment gateway integration, retry of ambiguous writes, or demo-bill mutation.
`;

class SmokeFailure extends Error {}
const requireThat = (condition, message) => { if (!condition) throw new SmokeFailure(message); };
let currentStep = 'configuration';

function options(args, env) {
  const config = { baseUrl: env.OPENWATER_BASE_URL || 'http://127.0.0.1:8088', allowWrites: false, timeoutMs: 10000 };
  const seen = new Set();
  for (let i = 0; i < args.length; i++) {
    const flag = args[i];
    requireThat(!seen.has(flag), 'duplicate option');
    seen.add(flag);
    if (flag === '--allow-writes') config.allowWrites = true;
    else if (flag === '--base-url' || flag === '--timeout-ms') {
      const value = args[++i];
      requireThat(typeof value === 'string' && value.length > 0 && !value.startsWith('--'), 'missing option value');
      if (flag === '--base-url') config.baseUrl = value;
      else {
        requireThat(/^\d+$/.test(value), 'timeout must be an integer');
        config.timeoutMs = Number(value);
      }
    } else throw new SmokeFailure('unknown option (see --help)');
  }
  let url;
  try { url = new URL(config.baseUrl); } catch { throw new SmokeFailure('invalid base URL'); }
  requireThat(['http:', 'https:'].includes(url.protocol), 'base URL requires http or https');
  requireThat(!url.username && !url.password, 'embedded URL credentials are forbidden');
  requireThat(url.pathname === '/' && !url.search && !url.hash, 'base URL must be a deployment origin');
  requireThat(Number.isSafeInteger(config.timeoutMs) && config.timeoutMs > 0 && config.timeoutMs <= 120000, 'timeout out of range');
  config.baseUrl = url.origin;
  return config;
}

async function step(name, action) {
  currentStep = name;
  const result = await action();
  console.log(`OK ${name}`);
  return result;
}

function client(config) {
  return async (path, { method = 'GET', token, body, query = {}, expected = 200, health = false } = {}) => {
    // Fail closed even if a future call site accidentally bypasses the write-mode branch.
    requireThat(config.allowWrites || method === 'GET' || (method === 'POST' && path === '/api/system/auth/login'), 'write mode is not enabled');
    const url = new URL(path, config.baseUrl);
    for (const [key, value] of Object.entries(query)) if (value !== undefined) url.searchParams.set(key, String(value));
    const signal = AbortSignal.timeout(config.timeoutMs);
    let response;
    let raw;
    try {
      response = await fetch(url, {
        method, redirect: 'error', signal,
        headers: { Accept: 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}),
          ...(body === undefined ? {} : { 'Content-Type': 'application/json' }) },
        ...(body === undefined ? {} : { body: JSON.stringify(body) }),
      });
      raw = await response.text(); // The same abort signal bounds body consumption too.
    } catch (cause) {
      throw new SmokeFailure(signal.aborted ? 'request timeout' : 'request transport failure (including refused redirects)', { cause });
    }
    if ((expected === 401 || expected === 403) && response.status === expected) return;
    requireThat(response.ok, `unexpected HTTP ${response.status}`);
    let payload;
    try { payload = JSON.parse(raw); } catch { throw new SmokeFailure('invalid JSON response'); }
    if (health) {
      requireThat(payload?.status === 'UP', 'health is not UP');
      return payload;
    }
    requireThat(payload && Number.isInteger(payload.code), 'missing numeric business status');
    // Do not mistake HTTP 500 + code=403, or 401 instead of 403, for an expected denial.
    requireThat(payload.code === expected, `unexpected business status ${payload.code}`);
    return payload.data;
  };
}

function records(data) {
  requireThat(data && Array.isArray(data.records), 'invalid page records');
  for (const key of ['total', 'current', 'size']) {
    requireThat(data[key] !== null && data[key] !== '' && data[key] !== undefined && Number.isFinite(Number(data[key])) && Number(data[key]) >= 0, 'invalid page metadata');
  }
  return data.records;
}

function entityId(entity) {
  const value = entity?.id;
  requireThat((typeof value === 'string' && /^[1-9]\d*$/.test(value)) || (Number.isSafeInteger(value) && value > 0), 'missing or unsafe entity ID');
  return String(value);
}

// Compare money in integer cents, accepting the backend's JSON numbers or decimal strings.
function cents(value) {
  const text = String(value);
  requireThat(/^-?\d+(?:\.\d{1,2})?$/.test(text), 'invalid currency value');
  const [whole, fraction = ''] = text.replace(/^-/, '').split('.');
  const absolute = BigInt(whole) * 100n + BigInt(fraction.padEnd(2, '0'));
  const result = Number(text.startsWith('-') ? -absolute : absolute);
  requireThat(Number.isSafeInteger(result), 'unsafe currency value');
  return result;
}
const money = (amount) => (amount / 100).toFixed(2);

async function writeChain(api, admin, operator, tiers) {
  // Fits asset customer_no/company_code VARCHAR(32), with a fresh random suffix per run.
  const prefix = `SMK-${Date.now().toString(36)}-${randomUUID().replaceAll('-', '').slice(0, 12)}`;
  console.log(`STATUS write-mode prefix=${prefix}`);
  try {
    // Prefer an existing usable global tier; otherwise a suitable scoped tier. Never edit one.
    const suitable = tiers.filter((tier) => tier.status === 1 && Number(tier.minTon) === 0 &&
      Number(tier.pricePerTon) > 0 && (tier.maxTon == null || Number(tier.maxTon) >= 10) &&
      (tier.companyCode == null || (typeof tier.companyCode === 'string' && tier.companyCode.length > 0 && tier.companyCode.length <= 32)));
    const tier = suitable.find((item) => item.companyCode == null) || suitable[0];
    const companyCode = tier?.companyCode || prefix;
    const customerNo = `${prefix}-C`;
    const meterNo = `${prefix}-M`;
    const customerName = `${prefix} smoke`;
    const common = { customerNo, companyCode };
    const post = (path, body, query, token = admin, expected = 200) => api(path, { method: 'POST', token, body, query, expected });
    if (!tier) {
      await step('create isolated price configuration', async () => {
        const saved = await post('/api/metering/price-tier/save', {
          tierName: prefix, companyCode, minTon: 0, maxTon: null, pricePerTon: 2.8, status: 1,
        });
        // Controller returns Result<Boolean>, not the frontend savePriceTier<T> declaration.
        requireThat(saved === true, 'price creation was not acknowledged');
      });
    }
    const customer = await step('create isolated customer', async () => {
      const saved = await post('/api/asset/customer/save', { ...common, customerName, customerType: 1, waterUseType: 1, remark: prefix });
      entityId(saved);
      requireThat(saved.customerNo === customerNo && saved.status === 0, 'unexpected customer identity/state');
      return saved;
    });
    const profile = () => api(`/api/asset/customer/profile/${encodeURIComponent(entityId(customer))}`, { token: admin });
    await step('create isolated meter', async () => {
      const saved = await post('/api/asset/meter/save', { ...common, meterNo, meterModel: 'smoke', remark: prefix });
      entityId(saved);
      requireThat(saved.meterNo === meterNo && saved.customerNo === customerNo && saved.status === 0, 'unexpected meter identity/state');
    });
    const reading = { ...common, customerName, meterNo, lastRead: 0, currentRead: 10,
      readTime: new Date().toISOString().slice(0, 19), readType: 'manual' };
    const savedReading = await step('submit isolated reading', async () => {
      const saved = await post('/api/metering/meter/submit', reading);
      entityId(saved);
      requireThat(saved.customerNo === customerNo && saved.meterNo === meterNo && Number(saved.usageAmount) === 10, 'reading usage/identity mismatch');
      return saved;
    });
    await step('reading natural-key retry', async () => {
      const saved = await post('/api/metering/meter/submit', reading);
      requireThat(entityId(saved) === entityId(savedReading), 'reading retry created another record');
      const data = await profile();
      requireThat(data.meterReads?.length === 1, 'reading retry persisted duplicates');
    });
    const billBody = { ...common, customerName, billNo: `${prefix}-B`, billMonth: `${reading.readTime.slice(0, 7)}-01`,
      usageAmount: Number(savedReading.usageAmount), sewageFee: 0, extraFee: 0 };
    const bill = await step('generate isolated bill with server pricing', async () => {
      const saved = await post('/api/billing/generate', billBody);
      entityId(saved);
      requireThat(saved.billNo === billBody.billNo && saved.customerNo === customerNo, 'bill identity mismatch');
      requireThat(cents(saved.totalAmount) >= 2 && cents(saved.totalAmount) === cents(saved.waterFee), 'invalid calculated bill total');
      requireThat(saved.status === 0 && cents(saved.paidAmount) === 0, 'new bill was already paid');
      return saved;
    });
    const total = cents(bill.totalAmount);
    // Deliberately >= half the bill: catches premature paid status from SQL SET evaluation order.
    const firstAmount = Math.ceil(total * 0.6);
    const secondAmount = total - firstAmount;
    requireThat(secondAmount > 0, 'bill total too small for two payments');
    await step('bill natural-key retry', async () => {
      const saved = await post('/api/billing/generate', billBody);
      requireThat(entityId(saved) === entityId(bill) && saved.billNo === bill.billNo, 'bill retry created another record');
    });

    async function checkState(paid, status, expectedPayments) {
      const data = await profile();
      requireThat(data.customer?.customerNo === customerNo && data.customer.status === 0, 'isolated customer changed');
      requireThat(Array.isArray(data.meters) && data.meters.length === 1 && data.meters[0].meterNo === meterNo && data.meters[0].status === 0, 'isolated meter changed');
      requireThat(Array.isArray(data.meterReads) && data.meterReads.length === 1 && entityId(data.meterReads[0]) === entityId(savedReading), 'isolated reading changed');
      requireThat(Array.isArray(data.bills) && data.bills.length === 1 && data.bills[0].billNo === bill.billNo, 'isolated bill missing/duplicated');
      const persisted = data.bills[0];
      requireThat(cents(persisted.totalAmount) === total && cents(persisted.paidAmount) === paid && persisted.status === status, 'persisted bill amount/status mismatch');
      requireThat(Array.isArray(data.payments) && data.payments.length === expectedPayments.length, 'unexpected persisted payment count');
      for (const payment of expectedPayments) {
        const persistedPayment = data.payments.find((p) => p.paymentNo === payment.paymentNo);
        requireThat(persistedPayment && persistedPayment.billNo === bill.billNo && persistedPayment.customerNo === customerNo &&
          persistedPayment.payStatus === payment.payStatus && cents(persistedPayment.payAmount) === cents(payment.payAmount), 'persisted payment amount/status mismatch');
      }
      const activePaid = data.payments.filter((p) => p.payStatus === 2).reduce((sum, p) => sum + cents(p.payAmount), 0);
      requireThat(activePaid === paid, 'payment/bill ledger mismatch');
      return data;
    }

    async function unchanged(name, action) {
      await step(name, async () => {
        const before = await profile();
        await action();
        requireThat(isDeepStrictEqual(await profile(), before), 'rejected/replayed request changed persisted data');
      });
    }

    async function createPayment(suffix, amount) {
      return step(`create isolated payment ${suffix}`, async () => {
        const saved = await post('/api/payment/create', { ...common, billNo: bill.billNo,
          paymentNo: `${prefix}-P${suffix}`, payAmount: money(amount), payChannel: 'counter' });
        entityId(saved);
        requireThat(saved.paymentNo === `${prefix}-P${suffix}` && saved.billNo === bill.billNo &&
          saved.payStatus === 0 && cents(saved.payAmount) === amount, 'unexpected created payment');
        return saved;
      });
    }
    const p1 = await createPayment('1', firstAmount);
    const trade1 = `${prefix}-T1`;
    const confirmation = (payment, tradeNo, token = admin, expected = 200) => post('/api/payment/success', undefined,
      { paymentNo: payment.paymentNo, tradeNo }, token, expected);
    const refund = (payment, amount, token = admin, expected = 200) => post('/api/payment/refund', undefined,
      { paymentNo: payment.paymentNo, amount: amount === undefined ? undefined : money(amount) }, token, expected);
    await unchanged('payment business-number retry', async () => {
      const saved = await post('/api/payment/create', { ...common, billNo: bill.billNo, paymentNo: p1.paymentNo,
        payAmount: p1.payAmount, payChannel: 'counter' });
      requireThat(entityId(saved) === entityId(p1), 'payment retry created another record');
    });
    await step('verify initial isolated ledger', () => checkState(0, 0, [p1]));
    await unchanged('operator reading write denied', () => post('/api/metering/meter/submit', reading, undefined, operator, 403));
    await unchanged('operator payment confirmation denied', () => confirmation(p1, trade1, operator, 403));
    await unchanged('operator bill settlement denied', () => post('/api/billing/settle', undefined,
      { billNo: bill.billNo, paidAmount: money(firstAmount) }, operator, 403));
    await step('manual confirmation and partial settlement', async () => {
      const saved = await confirmation(p1, trade1);
      requireThat(saved?.payStatus === 2 && saved.tradeNo === trade1, 'payment was not confirmed');
      p1.payStatus = 2;
      await checkState(firstAmount, 0, [p1]);
    });
    await unchanged('duplicate confirmation does not credit twice', () => confirmation(p1, trade1));
    await unchanged('conflicting trade number rejected', () => confirmation(p1, `${prefix}-OTHER`, admin, 1301));
    await unchanged('over-settlement rejected', () => post('/api/billing/settle', undefined,
      { billNo: bill.billNo, paidAmount: money(secondAmount + 1) }, admin, 1501));

    const p2 = await createPayment('2', secondAmount);
    const trade2 = `${prefix}-T2`;
    await step('second confirmation settles full bill', async () => {
      const saved = await confirmation(p2, trade2);
      requireThat(saved?.payStatus === 2 && saved.tradeNo === trade2, 'second payment was not confirmed');
      p2.payStatus = 2;
      await checkState(total, 1, [p1, p2]);
    });
    await unchanged('fully paid confirmation retry', () => confirmation(p2, trade2));
    await unchanged('settled bill refuses duplicate settlement', () => post('/api/billing/settle', undefined,
      { billNo: bill.billNo, paidAmount: money(secondAmount) }, admin, 1501));
    await unchanged('operator refund denied', () => refund(p1, firstAmount, operator, 403));
    await unchanged('over-refund rejected', () => refund(p1, firstAmount + 1, admin, 1301));

    let reconcileId;
    async function reconcile(name, paid, status) {
      await step(name, async () => {
        // Never send []: that endpoint shape triggers a global auto-reconcile of demo bills.
        // This is the manual reconcile contract, using amounts just read from the isolated ledger.
        const data = await profile();
        const paidFromLedger = data.payments.filter((p) => p.payStatus === 2).reduce((sum, p) => sum + cents(p.payAmount), 0);
        requireThat(paidFromLedger === paid && cents(data.bills[0].paidAmount) === paid, 'reconcile source ledger mismatch');
        const saved = await post('/api/payment/reconcile/run', [{ ...common, billNo: bill.billNo, paymentNo: p2.paymentNo,
          billAmount: money(total), paidAmount: money(paidFromLedger), remark: prefix }]);
        requireThat(Array.isArray(saved) && saved.length === 1, 'unexpected reconciliation result');
        const record = saved[0];
        requireThat(record.billNo === bill.billNo && record.status === status && cents(record.billAmount) === total &&
          cents(record.paidAmount) === paid && cents(record.diffAmount) === paid - total, 'reconciliation amounts/status mismatch');
        if (reconcileId) requireThat(entityId(record) === reconcileId, 'reconciliation update created a duplicate');
        reconcileId = entityId(record);
        const persisted = records(await api('/api/payment/reconcile/page', { token: admin, query: { current: 1, size: 100 } }))
          .find((r) => String(r.id) === reconcileId);
        requireThat(persisted && persisted.billNo === bill.billNo && persisted.status === status &&
          cents(persisted.diffAmount) === paid - total, 'reconciliation not persisted');
      });
    }
    await reconcile('reconcile fully paid isolated bill', total, 1);
    await step('refund preserves second payment and rolls bill back', async () => {
      const saved = await refund(p1, firstAmount);
      requireThat(saved?.payStatus === 4, 'refund was not recorded');
      p1.payStatus = 4;
      await checkState(secondAmount, 2, [p1, p2]);
    });
    await unchanged('refund retry does not roll back twice', () => refund(p1, firstAmount));
    await unchanged('refunded payment cannot be reconfirmed', () => confirmation(p1, trade1, admin, 1301));
    await reconcile('reconcile partial refund mismatch', secondAmount, 2);
    await step('full refund default returns bill to unpaid', async () => {
      const saved = await refund(p2);
      requireThat(saved?.payStatus === 4, 'full refund was not recorded');
      p2.payStatus = 4;
      await checkState(0, 0, [p1, p2]);
    });
    await unchanged('full refund retry leaves ledger unchanged', () => refund(p2));
    await reconcile('reconcile fully refunded mismatch', 0, 2);
    await step('verify final isolated ledger', () => checkState(0, 0, [p1, p2]));

    async function icCardChain(post) {
      const cardNo = `${prefix}-IC`;
      const cardState = async () => {
        const card = records(await api('/api/payment/iccard/page', { token: admin, query: { current: 1, size: 100 } }))
          .find((c) => c.cardNo === cardNo);
        requireThat(card, 'IC card not found in page listing');
        return card;
      };
      async function cardUnchanged(name, action) {
        await step(name, async () => {
          const before = await cardState();
          await action();
          requireThat(isDeepStrictEqual(await cardState(), before), 'rejected/replayed IC card request changed persisted state');
        });
      }

      const opened = await step('create isolated IC card', async () => {
        const saved = await post('/api/payment/iccard/open', { cardNo, customerNo, companyCode });
        entityId(saved);
        requireThat(saved.cardNo === cardNo && saved.status === 0 && cents(saved.balance) === 0, 'unexpected IC card state');
        return saved;
      });
      await cardUnchanged('duplicate IC card open rejected', () =>
        post('/api/payment/iccard/open', { cardNo, customerNo, companyCode }, undefined, admin, 1401));
      await step('recharge isolated IC card', async () => {
        const saved = await post('/api/payment/iccard/recharge', undefined, { cardNo, amount: money(2500) });
        requireThat(cents(saved.balance) === 2500 && cents(saved.totalRecharge) === 2500, 'IC card recharge not applied');
      });
      await cardUnchanged('IC card recharge amount must be positive', () =>
        post('/api/payment/iccard/recharge', undefined, { cardNo, amount: money(0) }, admin, 1401));
      await step('consume isolated IC card', async () => {
        const saved = await post('/api/payment/iccard/consume', undefined, { cardNo, amount: money(2000) });
        requireThat(cents(saved.balance) === 500, 'IC card consume not applied');
      });
      await cardUnchanged('IC card over-consume rejected', () =>
        post('/api/payment/iccard/consume', undefined, { cardNo, amount: money(501) }, admin, 1401));
      await step('report isolated IC card lost', async () => {
        const saved = await post('/api/payment/iccard/report-loss', undefined, { cardNo });
        requireThat(saved.status === 1, 'IC card was not marked lost');
      });
      await cardUnchanged('lost IC card recharge denied', () =>
        post('/api/payment/iccard/recharge', undefined, { cardNo, amount: money(100) }, admin, 1401));
      await cardUnchanged('lost IC card consume denied', () =>
        post('/api/payment/iccard/consume', undefined, { cardNo, amount: money(100) }, admin, 1401));
      const persisted = await cardState();
      requireThat(persisted.status === 1 && cents(persisted.balance) === 500, 'IC card final state mismatch');
    }

    await icCardChain(post);
  } finally {
    // Report even if a request timed out after the server committed. Never claim zero residue.
    console.log(`RETAINED prefix=${prefix}; test data is not cleaned up; destroy the disposable environment/volume after acceptance.`);
  }
}

async function main() {
  if (process.argv.slice(2).length === 1 && process.argv[2] === '--help') { console.log(HELP); return; }
  requireThat(Number(process.versions.node.split('.')[0]) >= 22, 'Node >=22 is required');
  const config = options(process.argv.slice(2), process.env);
  const api = client(config);
  await step('health', () => api('/actuator/health', { health: true }));
  async function login(role, username, password) {
    return step(`${role} login`, async () => {
      const data = await api('/api/system/auth/login', { method: 'POST', body: { username, password } });
      requireThat(typeof data?.accessToken === 'string' && data.accessToken.length > 0 && !/[\r\n]/.test(data.accessToken), 'login did not return a usable accessToken');
      return data.accessToken;
    });
  }
  const admin = await login('admin', process.env.SMOKE_ADMIN_USERNAME || 'admin', process.env.SMOKE_ADMIN_PASSWORD || 'admin123');
  const operator = await login('operator', process.env.SMOKE_OPERATOR_USERNAME || 'operator', process.env.SMOKE_OPERATOR_PASSWORD || '123456');
  requireThat(admin !== operator, 'admin and operator sessions must differ');
  await step('anonymous read denied with 401', () => api('/api/billing/page', { expected: 401 }));
  await step('operator read denied with 403', () => api('/api/billing/page', { token: operator, expected: 403 }));
  for (const [name, path] of [
    ['customers read', '/api/asset/customer/page'], ['meters read', '/api/asset/meter/page'],
    ['readings read', '/api/metering/meter/page'], ['bills read', '/api/billing/page'],
    ['payments read', '/api/payment/page'], ['reconciliation read', '/api/payment/reconcile/page'],
  ]) {
    await step(name, async () => records(await api(path, { token: admin, query: { current: 1, size: 10 } })));
  }
  const tiers = await step('enabled price tiers read', async () => {
    const data = await api('/api/metering/price-tier/list', { token: admin, query: { status: 1 } });
    requireThat(Array.isArray(data), 'invalid price tier list');
    return data;
  });
  await step('monthly report read', async () => {
    const data = await api('/api/report/monthly', { token: admin, query: { year: new Date().getFullYear() } });
    requireThat(data && Array.isArray(data.rows) && data.summary && typeof data.summary === 'object', 'invalid monthly report');
  });
  if (config.allowWrites) await writeChain(api, admin, operator, tiers);
  console.log(`OK smoke ${config.allowWrites ? 'write' : 'read-only'} mode`);
}

try {
  await main();
} catch (error) {
  // Fail on every exception; server messages/fetch URLs/stack traces may contain secrets.
  // Preserve the actual cause in the thrown error internally; only emit our controlled status.
  console.error(`FAIL ${currentStep}: ${error instanceof SmokeFailure ? error.message : 'unexpected internal exception'}`);
  process.exitCode = 1;
}
