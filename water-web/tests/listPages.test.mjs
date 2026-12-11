import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import ts from 'typescript'
import { ref, reactive, computed } from 'vue'
import { createLatestRequest } from '../src/utils/latestRequest.ts'

function createPage(name) {
  const source = readFileSync(new URL(`../src/views/${name}/index.vue`, import.meta.url), 'utf8')
  const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
  const mounted = []
  const unmounted = []
  const requests = []
  const pageRequest = (params) => new Promise((resolve, reject) => {
    requests.push({ params, resolve, reject })
  })
  const modules = {
    vue: { ref, reactive, computed, onMounted: fn => mounted.push(fn), onUnmounted: fn => unmounted.push(fn) },
    'element-plus': {},
    '@/api/billing': { pageBilling: pageRequest },
    '@/api/payment': { pagePayment: pageRequest },
    '@/utils/latestRequest': { createLatestRequest },
    '@/utils/format': {},
    '@/store/user': { useUserStore: () => ({ hasRole: () => true }) }
  }
  const { outputText } = ts.transpileModule(`${script}\nexport const view = { list, total, loading, query, loadData }`, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  })
  const exports = {}
  runInNewContext(outputText, {
    exports,
    require(id) {
      assert.ok(Object.hasOwn(modules, id), `Unexpected dependency: ${id}`)
      return modules[id]
    }
  })
  return {
    ...exports.view,
    requests,
    mount: () => Promise.all(mounted.map(fn => fn())),
    unmount: () => unmounted.forEach(fn => fn())
  }
}

function response(label, total = '1') {
  return { code: 200, data: { records: [{ label }], total } }
}

for (const name of ['billing', 'payment']) {
  test(`${name}: only the latest result updates rows and total using a query snapshot`, async () => {
    const page = createPage(name)
    const first = page.mount()
    page.query.current = 2
    const second = page.loadData()
    assert.equal(page.requests[0].params.current, 1)
    assert.equal(page.requests[1].params.current, 2)

    page.requests[1].resolve(response('new', '2'))
    await second
    page.requests[0].resolve(response('old', '9'))
    await first

    assert.equal(page.list.value[0].label, 'new')
    assert.equal(page.total.value, 2)
    assert.equal(page.loading.value, false)
  })

  test(`${name}: finishing an older request keeps loading until the latest request settles`, async () => {
    const page = createPage(name)
    const first = page.mount()
    const second = page.loadData()
    page.requests[0].resolve(response('old'))
    await first
    assert.equal(page.loading.value, true)
    assert.equal(page.list.value.length, 0)

    page.requests[1].reject(new Error('network failure'))
    await second
    assert.equal(page.loading.value, false)
    assert.equal(page.list.value.length, 0)
  })

  test(`${name}: a failed refresh retains existing rows and total`, async () => {
    const page = createPage(name)
    const initial = page.mount()
    page.requests[0].resolve(response('saved result', '7'))
    await initial

    const refresh = page.loadData()
    page.requests[1].reject(new Error('refresh failed'))
    await refresh

    assert.equal(page.list.value[0].label, 'saved result')
    assert.equal(page.total.value, 7)
    assert.equal(page.loading.value, false)
  })

  test(`${name}: unmounting blocks pending responses and subsequent list requests`, async () => {
    const page = createPage(name)
    const pending = page.mount()
    page.unmount()
    page.requests[0].resolve(response('after unmount', '3'))
    await pending

    assert.equal(page.list.value.length, 0)
    assert.equal(page.total.value, 0)
    assert.equal(page.loading.value, true)
    await page.loadData()
    assert.equal(page.requests.length, 1)
  })
}
