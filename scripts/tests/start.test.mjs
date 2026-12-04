import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { existsSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import test from 'node:test'

const root = fileURLToPath(new URL('../../', import.meta.url))
const gitBash = path.join(process.env.ProgramFiles || 'C:/Program Files', 'Git/bin/bash.exe')
const shells = [
  { name: 'Shell', command: process.platform === 'win32' && existsSync(gitBash) ? gitBash : 'bash', args: ['scripts/start.sh', '--init-only', '--env-file'] },
  { name: 'PowerShell', command: 'pwsh', args: ['-NoProfile', '-File', 'scripts/start.ps1', '-InitOnly', '-EnvFile'] },
]

for (const shell of shells) {
  const available = !spawnSync(shell.command, ['--version']).error

  test(`${shell.name}: reject invalid existing configuration before startup`, { skip: !available }, () => {
    const dir = mkdtempSync(path.join(tmpdir(), 'openwater-start-invalid-'))
    const envFile = path.join(dir, '.env')
    try {
      writeFileSync(envFile, 'MYSQL_USER=openwater_app\nMYSQL_PASSWORD=short\nMYSQL_ROOT_PASSWORD=root\nWATER_JWT_SECRET=short\nWEB_PORT=70000\nWEB_BIND_ADDRESS=127.0.0.1\n')
      const result = spawnSync(shell.command, [...shell.args, envFile], { cwd: root, encoding: 'utf8' })
      assert.notEqual(result.status, 0)
      assert.match(`${result.stdout}${result.stderr}`, /MYSQL_PASSWORD|WATER_JWT_SECRET|WEB_PORT/)
      assert.doesNotMatch(`${result.stdout}${result.stderr}`, /short|root/)
    } finally {
      rmSync(dir, { recursive: true, force: true })
    }
  })
  test(`${shell.name}: initialize secrets once without exposing or overwriting them`, { skip: !available }, () => {
    const dir = mkdtempSync(path.join(tmpdir(), 'openwater-start-'))
    const envFile = path.join(dir, '.env')
    try {
      const first = spawnSync(shell.command, [...shell.args, envFile], { cwd: root, encoding: 'utf8' })
      assert.equal(first.status, 0, `${first.stdout}\n${first.stderr}`)
      const env = readFileSync(envFile, 'utf8')
      for (const key of ['MYSQL_PASSWORD', 'MYSQL_ROOT_PASSWORD', 'WATER_JWT_SECRET']) {
        const secret = env.match(new RegExp(`^${key}=([a-f0-9]{64})$`, 'm'))?.[1]
        assert.ok(secret, `${key} must be 32 random bytes encoded as hex`)
        assert.ok(!`${first.stdout}${first.stderr}`.includes(secret), 'secrets must not appear in logs')
      }
      const retained = `${env}\n# local customization\nWEB_PORT=18088\n`
      writeFileSync(envFile, retained)
      const second = spawnSync(shell.command, [...shell.args, envFile], { cwd: root, encoding: 'utf8' })
      assert.equal(second.status, 0, second.stderr)
      assert.equal(readFileSync(envFile, 'utf8'), retained)
    } finally {
      rmSync(dir, { recursive: true, force: true })
    }
  })
}
