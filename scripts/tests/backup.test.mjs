import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs'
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

function run(args) {
  return spawnSync(bash, [script, ...args], { cwd: root, encoding: 'utf8' })
}

test('backup help explains explicit output and restore confirmation', { skip: !available }, () => {
  const result = run(['--help'])
  assert.equal(result.status, 0)
  assert.match(result.stdout, /--output FILE/)
  assert.match(result.stdout, /--restore FILE --confirm-restore/)
})

test('restore refuses to run without explicit confirmation', { skip: !available }, () => {
  const result = run(['--restore', 'snapshot.sql'])
  assert.notEqual(result.status, 0)
  assert.match(`${result.stdout}${result.stderr}`, /confirm-restore/)
})

test('restore rejects missing and empty backup files without running Docker', { skip: !available }, () => {
  const missing = run(['--restore', 'missing.sql', '--confirm-restore'])
  assert.notEqual(missing.status, 0)
  const dir = mkdtempSync(path.join(tmpdir(), 'openwater-backup-'))
  const empty = path.join(dir, 'empty.sql')
  try {
    writeFileSync(empty, '')
    const result = run(['--restore', empty, '--confirm-restore'])
    assert.notEqual(result.status, 0)
    assert.match(`${result.stdout}${result.stderr}`, /empty/i)
    assert.doesNotMatch(`${result.stdout}${result.stderr}`, /password|secret/i)
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
})
