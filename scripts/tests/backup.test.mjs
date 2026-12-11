import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { after, before, test } from 'node:test'
import { existsSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('../../', import.meta.url))
const windows = process.platform === 'win32'
const bash = windows ? path.join(process.env.ProgramFiles || 'C:/Program Files', 'Git/bin/bash.exe') : 'bash'
const fixture = mkdtempSync(path.join(tmpdir(), 'openwater-backup-tools-'))
const sql = Buffer.from("-- 水务备份\r\nINSERT INTO demo VALUES ('中文 😀');\r\n", 'utf8')

function shellPath(file) {
  return windows ? file.replace(/^([A-Za-z]):/, (_, drive) => `/${drive.toLowerCase()}`).replaceAll('\\', '/') : file
}

before(() => {
  if (windows) {
    const source = path.join(fixture, 'DockerStub.cs')
    writeFileSync(source, `using System;
using System.IO;
class DockerStub {
  static int Main(string[] args) {
    if (args.Length == 2 && args[0] == "compose" && args[1] == "version") return 0;
    File.AppendAllText(Environment.GetEnvironmentVariable("BACKUP_TEST_CALLS"), string.Join("\\n", args) + "\\n");
    string mode = Environment.GetEnvironmentVariable("BACKUP_TEST_MODE");
    if (Array.Exists(args, a => a.Contains("mysqldump"))) {
      if (mode == "race") File.WriteAllBytes(Environment.GetEnvironmentVariable("BACKUP_TEST_TARGET"), new byte[] { 111, 108, 100 });
      if (mode != "empty") {
        byte[] data = Convert.FromBase64String(Environment.GetEnvironmentVariable("BACKUP_TEST_SQL"));
        using (Stream output = Console.OpenStandardOutput()) output.Write(data, 0, data.Length);
      }
    } else {
      using (Stream input = Console.OpenStandardInput())
      using (Stream output = File.Create(Environment.GetEnvironmentVariable("BACKUP_TEST_INPUT"))) input.CopyTo(output);
    }
    return mode == "failure" ? 7 : 0;
  }
}`)
    const compiler = path.join(process.env.WINDIR, 'Microsoft.NET/Framework64/v4.0.30319/csc.exe')
    const result = spawnSync(compiler, ['/nologo', `/out:${path.join(fixture, 'docker.exe')}`, source], { encoding: 'utf8' })
    assert.equal(result.status, 0, `${result.stdout}${result.stderr}`)
  } else {
    const stub = path.join(fixture, 'docker.mjs')
    writeFileSync(stub, `import fs from 'node:fs';
const args = process.argv.slice(2);
if (args.length === 2 && args[0] === 'compose' && args[1] === 'version') process.exit(0);
fs.appendFileSync(process.env.BACKUP_TEST_CALLS, args.join('\\n') + '\\n');
const mode = process.env.BACKUP_TEST_MODE;
if (args.some(arg => arg.includes('mysqldump'))) {
  if (mode === 'race') fs.writeFileSync(process.env.BACKUP_TEST_TARGET, 'old');
  if (mode !== 'empty') process.stdout.write(Buffer.from(process.env.BACKUP_TEST_SQL, 'base64'));
} else fs.writeFileSync(process.env.BACKUP_TEST_INPUT, fs.readFileSync(0));
process.exitCode = mode === 'failure' ? 7 : 0;
`)
    writeFileSync(path.join(fixture, 'docker'), `#!/usr/bin/env bash\nexec '${process.execPath.replaceAll("'", "'\\''")}' '${stub.replaceAll("'", "'\\''")}' "$@"\n`, { mode: 0o755 })
  }
})
after(() => rmSync(fixture, { recursive: true, force: true }))

const runners = [{ name: 'Bash', command: bash, shell: true }]
if (windows) {
  runners.push({ name: 'Windows PowerShell 5.1', command: 'powershell.exe' }, { name: 'PowerShell 7', command: 'pwsh.exe' })
}

for (const runner of runners) {
  const probe = spawnSync(runner.command, runner.shell ? ['--version'] : ['-NoProfile', '-Command', '$PSVersionTable.PSVersion.ToString()'])
  assert.equal(probe.error, undefined, `${runner.name} is required: ${probe.error?.message}`)
  assert.equal(probe.status, 0, `${runner.name} version probe failed`)
  function scenario(t) {
    const dir = mkdtempSync(path.join(tmpdir(), 'openwater-backup-case-'))
    t.after(() => rmSync(dir, { recursive: true, force: true }))
    const envFile = path.join(dir, 'test.env')
    const target = path.join(dir, 'snapshot with spaces.sql')
    const input = path.join(dir, 'received.sql')
    const calls = path.join(dir, 'calls')
    writeFileSync(envFile, '# isolated test configuration\n')
    function run(options = {}, mode = 'success', changeLocation = false) {
      const args = []
      const names = runner.shell
        ? { env: '--env-file', output: '--output', restore: '--restore', confirm: '--confirm-restore', help: '--help' }
        : { env: '-EnvFile', output: '-Output', restore: '-Restore', confirm: '-ConfirmRestore', help: '-Help' }
      for (const [key, value] of Object.entries({ env: envFile, ...options })) {
        args.push(names[key])
        if (value !== true) args.push(runner.shell ? shellPath(value) : value)
      }
      const script = path.join(root, `scripts/backup.${runner.shell ? 'sh' : 'ps1'}`)
      const psQuote = value => `'${value.replaceAll("'", "''")}'`
      const invocation = changeLocation
        ? ['-Command', `Set-Location -LiteralPath ${psQuote(dir)}; & ${psQuote(script)} ${args.map(arg => Object.values(names).includes(arg) ? arg : psQuote(arg)).join(' ')}`]
        : ['-File', script, ...args]
      return spawnSync(runner.command, runner.shell ? [shellPath(script), ...args] : ['-NoProfile', '-NonInteractive', '-ExecutionPolicy', 'Bypass', ...invocation], {
        cwd: changeLocation ? fixture : dir, encoding: 'utf8', timeout: 20000,
        env: { ...process.env, PATH: `${fixture}${path.delimiter}${process.env.PATH}`, BACKUP_TEST_CALLS: calls, BACKUP_TEST_INPUT: input, BACKUP_TEST_TARGET: target, BACKUP_TEST_MODE: mode, BACKUP_TEST_SQL: sql.toString('base64') },
      })
    }
    return { dir, target, input, calls, run }
  }
  function check(name, fn) { test(`${runner.name}: ${name}`, fn) }
  function failed(result) {
    assert.equal(result.error, undefined, result.error?.message)
    assert.equal(result.signal, null)
    assert.equal(typeof result.status, 'number')
    assert.notEqual(result.status, 0, `${result.stdout}${result.stderr}`)
    assert.doesNotMatch(result.stdout, /Created database backup|Restored database/)
  }
  function clean(dir) { assert.equal(readdirSync(dir).some(name => name.endsWith('.tmp')), false) }

  check('help is executable without configuration', t => {
    const { dir, run } = scenario(t)
    const result = run({ env: path.join(dir, 'missing.env'), help: true })
    assert.equal(result.status, 0, `${result.stdout}${result.stderr}`)
    assert.match(result.stdout, /Usage:/)
  })
  check('rejects missing mode before reading configuration', t => {
    const { dir, calls, run } = scenario(t)
    const result = run({ env: path.join(dir, 'missing.env') })
    failed(result)
    assert.match(`${result.stdout}${result.stderr}`, /specify .*FILE/)
    assert.equal(existsSync(calls), false)
  })
  check('restore requires explicit confirmation before configuration access', t => {
    const { dir, target, calls, run } = scenario(t)
    const result = run({ env: path.join(dir, 'missing.env'), restore: target })
    failed(result)
    assert.match(`${result.stdout}${result.stderr}`, /restore requires/)
    assert.equal(existsSync(calls), false)
  })
  check('backup rejects restore confirmation', t => {
    const { target, calls, run } = scenario(t)
    const result = run({ output: target, confirm: true })
    failed(result)
    assert.match(`${result.stdout}${result.stderr}`, /only valid with/)
    assert.equal(existsSync(calls), false)
  })
  check('restore rejects missing and empty files', t => {
    const { target, calls, run } = scenario(t)
    failed(run({ restore: target, confirm: true }))
    writeFileSync(target, '')
    failed(run({ restore: target, confirm: true }))
    assert.equal(existsSync(calls), false)
  })
  check('restores SQL bytes unchanged from a path containing spaces', t => {
    const { target, input, run } = scenario(t)
    writeFileSync(target, sql)
    const result = run({ restore: target, confirm: true })
    assert.equal(result.status, 0, `${result.stdout}${result.stderr}`)
    assert.deepEqual(readFileSync(input), sql)
  })
  if (!runner.shell) {
    check('restores relative paths after PowerShell location changes', t => {
      const { target, input, run } = scenario(t)
      writeFileSync(target, sql)
      const result = run({ restore: path.basename(target), confirm: true }, 'success', true)
      assert.equal(result.status, 0, `${result.stdout}${result.stderr}`)
      assert.deepEqual(readFileSync(input), sql)
    })
    check('exports relative paths after PowerShell location changes', t => {
      const { target, run } = scenario(t)
      const result = run({ env: 'test.env', output: path.basename(target) }, 'success', true)
      assert.equal(result.status, 0, `${result.stdout}${result.stderr}`)
      assert.deepEqual(readFileSync(target), sql)
    })
  }
  check('restore reports native process failure', t => {
    const { target, input, calls, run } = scenario(t)
    writeFileSync(target, sql)
    failed(run({ restore: target, confirm: true }, 'failure'))
    assert.match(readFileSync(calls, 'utf8'), /exec mysql -uroot openwater/)
    assert.deepEqual(readFileSync(input), sql)
  })
  check('exports SQL bytes unchanged and removes temporary files', t => {
    const { dir, target, run } = scenario(t)
    const result = run({ output: target })
    assert.equal(result.status, 0, `${result.stdout}${result.stderr}`)
    assert.deepEqual(readFileSync(target), sql)
    clean(dir)
  })
  check('rejects existing output without calling database export', t => {
    const { dir, target, calls, run } = scenario(t)
    writeFileSync(target, 'old')
    failed(run({ output: target }))
    assert.equal(readFileSync(target, 'utf8'), 'old')
    assert.equal(existsSync(calls), false)
    clean(dir)
  })
  for (const mode of ['failure', 'empty']) {
    check(`${mode} export leaves no final or temporary backup`, t => {
      const { dir, target, calls, run } = scenario(t)
      failed(run({ output: target }, mode))
      assert.match(readFileSync(calls, 'utf8'), /exec mysqldump --single-transaction --routines --triggers -uroot openwater/)
      assert.equal(existsSync(target), false)
      clean(dir)
    })
  }
  check('publication refuses a concurrently created destination', t => {
    const { dir, target, run } = scenario(t)
    failed(run({ output: target }, 'race'))
    assert.equal(readFileSync(target, 'utf8'), 'old')
    clean(dir)
  })
}
