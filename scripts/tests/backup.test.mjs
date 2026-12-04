import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import test from 'node:test'

const root = fileURLToPath(new URL('../../', import.meta.url))
const script = process.platform === 'win32'
  ? `/d/${root.slice(3).replaceAll('\\', '/')}/scripts/backup.sh`
  : path.join(root, 'scripts/backup.sh')
const bash = process.platform === 'win32' ? path.join(process.env.ProgramFiles || 'C:/Program Files', 'Git/bin/bash.exe') : 'bash'
const available = !spawnSync(bash, ['--version']).error

function shellPath(file) {
  return process.platform === 'win32'
    ? file.replace(/^([A-Za-z]):/, (_, drive) => `/${drive.toLowerCase()}`).replaceAll('\\', '/')
    : file
}

function run(args, env = {}) {
  return spawnSync(bash, [script, ...args], { cwd: root, encoding: 'utf8', env: { ...process.env, ...env } })
}

test('backup help explains explicit output and restore confirmation', { skip: !available }, () => {
  const result = run(['--help'])
  assert.equal(result.status, 0)
  assert.match(result.stdout, /--output FILE/)
  assert.match(result.stdout, /--restore FILE --confirm-restore/)
})

test('restore refuses to run without explicit confirmation', { skip: !available }, () => {
  const dir = mkdtempSync(path.join(tmpdir(), 'openwater-unconfirmed-'))
  try {
    const result = run(['--env-file', shellPath(path.join(dir, '.env')), '--restore', 'snapshot.sql'])
    assert.notEqual(result.status, 0)
    assert.match(`${result.stdout}${result.stderr}`, /restore requires --confirm-restore/)
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
})

test('backup rejects restore confirmation', { skip: !available }, () => {
  const result = run(['--output', 'unused.sql', '--confirm-restore'])
  assert.notEqual(result.status, 0)
  assert.match(`${result.stdout}${result.stderr}`, /--confirm-restore is only valid with --restore/)
})

test('confirmed restore passes the backup to Docker', { skip: !available }, () => {
  const dir = mkdtempSync(path.join(tmpdir(), 'openwater-restore-'))
  const envFile = path.join(dir, '.env')
  const snapshot = path.join(dir, 'snapshot.sql')
  const input = path.join(dir, 'input.sql')
  const calls = path.join(dir, 'docker-calls')
  try {
    writeFileSync(envFile, '# isolated test configuration\n')
    writeFileSync(snapshot, 'SELECT 1;\n')
    writeFileSync(path.join(dir, 'docker'), `#!/usr/bin/env bash
set -euo pipefail
printf '%s\\n' "$*" >> "$BACKUP_TEST_CALLS"
if [[ "$1" == compose && "$2" == version ]]; then exit 0; fi
cat > "$BACKUP_TEST_INPUT"
`, { mode: 0o755 })
    const result = run(['--env-file', shellPath(envFile), '--restore', shellPath(snapshot), '--confirm-restore'], {
      PATH: `${dir}${path.delimiter}${process.env.PATH}`,
      BACKUP_TEST_CALLS: shellPath(calls),
      BACKUP_TEST_INPUT: shellPath(input),
    })
    assert.equal(result.status, 0, `${result.stdout}${result.stderr}`)
    assert.match(result.stdout, /Restored database/)
    assert.equal(readFileSync(input, 'utf8'), 'SELECT 1;\n')
    assert.match(readFileSync(calls, 'utf8'), /exec -T mysql sh -c .*exec mysql -uroot openwater/)
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
})

test('restore rejects missing and empty backup files without running Docker', { skip: !available }, () => {
  const dir = mkdtempSync(path.join(tmpdir(), 'openwater-backup-'))
  const empty = path.join(dir, 'zero-byte.sql')
  const envArgs = ['--env-file', shellPath(path.join(dir, '.env'))]
  try {
    const missing = run([...envArgs, '--restore', shellPath(path.join(dir, 'missing.sql')), '--confirm-restore'])
    assert.notEqual(missing.status, 0)
    assert.match(`${missing.stdout}${missing.stderr}`, /backup file not found/)
    writeFileSync(empty, '')
    const result = run([...envArgs, '--restore', shellPath(empty), '--confirm-restore'])
    assert.notEqual(result.status, 0)
    assert.match(`${result.stdout}${result.stderr}`, /backup file is empty/)
    assert.doesNotMatch(`${result.stdout}${result.stderr}`, /password|secret/i)
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
})
