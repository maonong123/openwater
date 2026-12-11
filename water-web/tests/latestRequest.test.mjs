import test from 'node:test'
import assert from 'node:assert/strict'
import { createLatestRequest } from '../src/utils/latestRequest.ts'

function deferred() {
  let resolve
  let reject
  const promise = new Promise((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

function createHarness() {
  const state = { loading: false, data: null, errors: [] }
  const latestRequest = createLatestRequest()
  const run = (request) => latestRequest.run(request, {
    onStart: () => { state.loading = true },
    onSuccess: (data) => { state.data = data },
    onError: (error) => { state.errors.push(error) },
    onFinally: () => { state.loading = false }
  })
  return { state, latestRequest, run }
}

test('only the latest response updates data when requests finish out of order', async () => {
  const { state, run } = createHarness()
  const first = deferred()
  const second = deferred()
  const firstRun = run(() => first.promise)
  const secondRun = run(() => second.promise)

  second.resolve({ rows: ['new'], total: 1 })
  await secondRun
  first.resolve({ rows: ['old'], total: 9 })
  await firstRun

  assert.deepEqual(state.data, { rows: ['new'], total: 1 })
  assert.equal(state.loading, false)
})

test('an earlier request finishing does not clear the latest loading state', async () => {
  const { state, run } = createHarness()
  const first = deferred()
  const second = deferred()
  const firstRun = run(() => first.promise)
  const secondRun = run(() => second.promise)

  first.resolve('old')
  await firstRun
  assert.equal(state.loading, true)

  second.resolve('new')
  await secondRun
  assert.equal(state.loading, false)
})

test('the latest failed request clears loading and retains the last successful data', async () => {
  const { state, run } = createHarness()
  await run(async () => 'previous result')

  const error = new Error('request failed')
  await assert.rejects(run(() => Promise.reject(error)), error)

  assert.equal(state.data, 'previous result')
  assert.equal(state.loading, false)
  assert.deepEqual(state.errors, [error])
})

test('a stale request failure does not affect the latest request state', async () => {
  const { state, run } = createHarness()
  const first = deferred()
  const second = deferred()
  const firstRun = run(() => first.promise)
  const secondRun = run(() => second.promise)

  first.reject(new Error('stale failure'))
  await assert.rejects(firstRun, /stale failure/)
  assert.equal(state.loading, true)
  assert.deepEqual(state.errors, [])

  second.resolve('latest result')
  await secondRun
  assert.equal(state.loading, false)
  assert.equal(state.data, 'latest result')
})

test('disposing prevents pending responses from updating state', async () => {
  const { state, latestRequest, run } = createHarness()
  const pending = deferred()
  const pendingRun = run(() => pending.promise)

  latestRequest.dispose()
  pending.resolve('after unmount')
  await pendingRun

  assert.equal(state.loading, true)
  assert.equal(state.data, null)
})

test('disposing prevents later requests from running or changing state', async () => {
  const { state, latestRequest, run } = createHarness()
  latestRequest.dispose()
  let calls = 0

  await run(async () => {
    calls++
    return 'after unmount'
  })

  assert.equal(calls, 0)
  assert.equal(state.loading, false)
  assert.equal(state.data, null)
})

test('disposing prevents a pending failure from calling state callbacks', async () => {
  const { state, latestRequest, run } = createHarness()
  const pending = deferred()
  const pendingRun = run(() => pending.promise)
  latestRequest.dispose()

  pending.reject(new Error('after unmount'))
  await assert.rejects(pendingRun, /after unmount/)

  assert.equal(state.loading, true)
  assert.deepEqual(state.errors, [])
})

test('a successful request can run after a previous request failed', async () => {
  const { state, run } = createHarness()
  await assert.rejects(run(() => Promise.reject(new Error('temporary failure'))), /temporary failure/)

  await run(async () => 'recovered')

  assert.equal(state.data, 'recovered')
  assert.equal(state.loading, false)
})
