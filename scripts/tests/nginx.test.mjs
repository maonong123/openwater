import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import test from 'node:test'

const root = fileURLToPath(new URL('../../', import.meta.url))

test('Nginx enables gzip text compression and immutable hashed asset caching', async () => {
  const config = await readFile(`${root}/openwater-web/deploy/nginx.conf`, 'utf8')
  // gzip 文本压缩：hashed 静态资源与 API JSON 都应被压缩
  assert.match(config, /gzip\s+on;/)
  assert.match(config, /gzip_types[^\n]*application\/javascript/)
  assert.match(config, /gzip_types[^\n]*text\/css/)
  assert.match(config, /gzip_types[^\n]*application\/json/)
  assert.match(config, /gzip_min_length\s+\d+;/)
  // Vite hashed 资源：immutable 一年缓存
  assert.match(config, /location\s+\/assets\/\s*\{/)
  assert.match(config, /max-age=31536000,\s*immutable/)
  // index.html 保持 no-cache，确保发版后立即拿到新 hash
  assert.match(config, /location\s+=\s+\/index\.html\s*\{/)
  assert.match(config, /Cache-Control\s+"no-cache"/)
})
