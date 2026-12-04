import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import test from 'node:test'

const root = fileURLToPath(new URL('../../', import.meta.url))

test('Dockerfiles use BuildKit cache mounts for dependency downloads', async () => {
  const [backend, frontend] = await Promise.all([
    readFile(`${root}/openwater-server/Dockerfile`, 'utf8'),
    readFile(`${root}/openwater-web/Dockerfile`, 'utf8'),
  ])
  assert.match(backend, /# syntax=docker\/dockerfile:1\.7/)
  assert.match(backend, /--mount=type=cache,id=openwater-maven/)
  assert.match(frontend, /# syntax=docker\/dockerfile:1\.7/)
  assert.match(frontend, /--mount=type=cache,id=openwater-npm/)
})
