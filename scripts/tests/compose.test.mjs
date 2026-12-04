import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import test from 'node:test'

const root = fileURLToPath(new URL('../../', import.meta.url))
const docker = spawnSync('docker', ['compose', 'version'], { encoding: 'utf8' })
const available = !docker.error && docker.status === 0

test('Compose bounds application resources, rotates logs, and propagates backend restarts', { skip: !available }, () => {
  const dir = mkdtempSync(path.join(tmpdir(), 'openwater-compose-'))
  const envFile = path.join(dir, '.env')
  try {
    writeFileSync(envFile, 'MYSQL_USER=test\nMYSQL_PASSWORD=test\nMYSQL_ROOT_PASSWORD=test\nWATER_JWT_SECRET=0123456789abcdef0123456789abcdef\n')
    const result = spawnSync('docker', ['compose', '--project-directory', root, '--env-file', envFile, '-f', 'docker-compose.yml', 'config', '--format', 'json'], { cwd: root, encoding: 'utf8' })
    assert.equal(result.status, 0, result.stderr)
    const config = JSON.parse(result.stdout)
    for (const service of ['backend', 'frontend']) {
      assert.ok(config.services[service].cpus)
      assert.ok(config.services[service].mem_limit)
      assert.equal(config.services[service].logging.driver, 'json-file')
      assert.ok(config.services[service].logging.options['max-size'])
    }
    assert.equal(config.services.frontend.depends_on.backend.restart, true)
    assert.equal(config.services.mysql.ports, undefined)
    assert.equal(config.services.redis.ports, undefined)
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
})
