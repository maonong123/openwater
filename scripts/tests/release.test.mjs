import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { mkdtempSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { gunzipSync } from 'node:zlib'
import test from 'node:test'

const script = fileURLToPath(new URL('../release.mjs', import.meta.url))

test('release archives contain supported sources and exclude credentials, caches and legacy files', () => {
  const dir = mkdtempSync(path.join(tmpdir(), 'openwater-release-'))
  try {
    const files = [
      'README.md', 'LICENSE', 'docker-compose.yml', '.env.example', '.github/workflows/ci.yml',
      'openwater-server/pom.xml', 'openwater-server/server/src/main/java/org/openwater/Example.java',
      'openwater-web/src/App.vue', 'openwater-web/package-lock.json', 'docs/deploy.md', 'scripts/start.sh',
      'openwater-web/deploy/nginx.conf',
      '.env', 'openwater-server/deploy/.env', 'openwater-server/server/target/leak.jar',
      'openwater-server/server/src/main/resources/application-local.yml',
      'openwater-server/server/src/main/resources/application-prod.yml',
      'openwater-web/node_modules/leak.js', 'openwater-web/dist/index.html', 'scripts/private.pem',
      'backups/openwater.sql', 'openwater-server/deploy/backups/openwater.sql',
      'water-web/src/App.vue', 'water-supply-platform/pom.xml', 'HANDOVER.md', 'docs/superpowers/private.md',
    ]
    for (const file of files) {
      mkdirSync(path.dirname(path.join(dir, file)), { recursive: true })
      writeFileSync(path.join(dir, file), file)
    }
    const output = path.join(dir, 'out', 'source.tar.gz')
    const args = [script, '--source-dir', dir, '--output', output]
    const result = spawnSync(process.execPath, args, { encoding: 'utf8' })
    assert.equal(result.status, 0, result.stderr)
    const archive = gunzipSync(readFileSync(output))
    const names = []
    for (let offset = 0; offset < archive.length && archive[offset];) {
      const header = archive.subarray(offset, offset + 512)
      const text = (from, to) => header.subarray(from, to).toString().replace(/\0.*$/s, '')
      names.push([text(345, 500), text(0, 100)].filter(Boolean).join('/'))
      const size = parseInt(text(124, 136).trim(), 8) || 0
      offset += 512 + Math.ceil(size / 512) * 512
    }
    for (const expected of files.slice(0, 12)) assert.ok(names.includes(`openwater/${expected}`), expected)
    for (const excluded of files.slice(12)) assert.ok(!names.includes(`openwater/${excluded}`), excluded)
    const before = readFileSync(output)
    const repeat = spawnSync(process.execPath, args, { encoding: 'utf8' })
    assert.equal(repeat.status, 0, repeat.stderr)
    assert.deepEqual(readFileSync(output), before, 'unchanged source must produce identical archives')
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
})
