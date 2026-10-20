import assert from 'node:assert/strict'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
const layoutPath = path.join(here, '..', 'src', 'layouts', 'MainLayout.vue')
const layout = fs.readFileSync(layoutPath, 'utf8')

assert.match(layout, /<Suspense\b/, '路由视图必须使用 Suspense 处理异步页面组件')
assert.match(layout, /#fallback/, '路由视图必须提供异步加载 fallback')
assert.match(layout, /route-loading/, '路由加载 fallback 必须有稳定的样式类')
assert.match(layout, /:key="route\.fullPath"/, '路由组件必须按 fullPath 建立稳定 key')

console.log('PASS: route loading contract')
