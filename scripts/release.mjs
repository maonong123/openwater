import { createHash } from 'node:crypto'
import { lstat, mkdir, readFile, readdir, writeFile } from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { gzipSync } from 'node:zlib'

const roots = new Set([
  'README.md', 'LICENSE', 'CONTRIBUTING.md', 'SECURITY.md', 'CHANGELOG.md', 'ROADMAP.md',
  '.editorconfig', '.gitattributes', '.env.example', '.gitignore', 'docker-compose.yml',
])
const directories = new Set(['openwater-server', 'openwater-web', 'scripts'])
const blocked = new Set(['node_modules', 'target', 'dist', '.git', '.env', '__pycache__', 'artifacts', 'logs', 'backups'])
const extensions = new Set(['.java', '.xml', '.sql', '.yml', '.yaml', '.properties', '.conf', '.json', '.ts', '.vue', '.css', '.scss', '.html', '.js', '.mjs', '.sh', '.ps1', '.md', '.svg', '.png', '.ico'])

function allowed(relative) {
  if (roots.has(relative)) return true
  if (relative === '.github/workflows/ci.yml') return true
  if (['docs/dev.md', 'docs/deploy.md'].includes(relative)) return true
  const parts = relative.split('/')
  if (!directories.has(parts[0]) || parts.some(part => blocked.has(part))) return false
  const name = parts.at(-1)
  if (name.startsWith('.env') || /\.(local|log|pem|key|p12|jks)$/i.test(name)) return false
  // Only application.yml is distributed; machine-specific profiles may contain credentials.
  if (/^application-(?!test\.)[^/]+\.(ya?ml|properties)$/i.test(name)) return false
  if (['Dockerfile', '.dockerignore', '.gitignore'].includes(name)) return true
  return extensions.has(path.posix.extname(name))
}

async function collect(root, relative = '') {
  const result = []
  const entries = await readdir(path.join(root, relative), { withFileTypes: true })
  for (const entry of entries.sort((a, b) => a.name.localeCompare(b.name, 'en'))) {
    const name = [relative, entry.name].filter(Boolean).join('/')
    if (entry.isSymbolicLink() || blocked.has(entry.name)) continue
    if (entry.isDirectory()) {
      if (!relative && !directories.has(entry.name) && !['docs', '.github'].includes(entry.name)) continue
      if (relative === 'docs' && entry.name === 'superpowers') continue
      result.push(...await collect(root, name))
    } else if (entry.isFile() && allowed(name)) {
      result.push(name)
    }
  }
  return result
}

function tarEntry(name, contents) {
  const header = Buffer.alloc(512)
  let filename = name
  let prefix = ''
  if (Buffer.byteLength(name) > 100) {
    const split = name.lastIndexOf('/', 155)
    prefix = name.slice(0, split)
    filename = name.slice(split + 1)
    if (split < 0 || Buffer.byteLength(prefix) > 155 || Buffer.byteLength(filename) > 100) {
      throw new Error(`Archive path is too long: ${name}`)
    }
  }
  const text = (value, offset, length) => header.write(value, offset, length, 'utf8')
  const octal = (value, offset, length) => text(value.toString(8).padStart(length - 1, '0') + '\0', offset, length)
  text(filename, 0, 100)
  octal(name.endsWith('.sh') ? 0o755 : 0o644, 100, 8)
  octal(0, 108, 8)
  octal(0, 116, 8)
  octal(contents.length, 124, 12)
  octal(0, 136, 12)
  header.fill(32, 148, 156)
  text('0', 156, 1)
  text('ustar\0', 257, 6)
  text('00', 263, 2)
  text(prefix, 345, 155)
  const checksum = header.reduce((sum, value) => sum + value, 0)
  text(checksum.toString(8).padStart(6, '0') + '\0 ', 148, 8)
  return [header, contents, Buffer.alloc((512 - contents.length % 512) % 512)]
}

async function main() {
  let root = fileURLToPath(new URL('../', import.meta.url))
  let output = path.join(root, 'artifacts/openwater-source.tar.gz')
  for (let index = 2; index < process.argv.length; index += 2) {
    const arg = process.argv[index]
    if (arg === '--help') {
      console.log('Usage: node scripts/release.mjs [--source-dir PATH] [--output FILE]')
      return
    }
    const value = process.argv[index + 1]
    if (!value || !['--source-dir', '--output'].includes(arg)) throw new Error('Expected --source-dir PATH or --output FILE')
    if (arg === '--source-dir') root = path.resolve(value)
    else output = path.resolve(value)
  }
  const files = await collect(root)
  if (!files.includes('README.md') || !files.includes('LICENSE')) throw new Error('Source root must contain README.md and LICENSE')
  const parts = []
  for (const file of files) {
    const absolute = path.join(root, file)
    if (!(await lstat(absolute)).isFile()) throw new Error(`Source changed during packaging: ${file}`)
    parts.push(...tarEntry(`openwater/${file}`, await readFile(absolute)))
  }
  parts.push(Buffer.alloc(1024))
  const archive = gzipSync(Buffer.concat(parts), { level: 9 })
  await mkdir(path.dirname(output), { recursive: true })
  await writeFile(output, archive)
  const hash = createHash('sha256').update(archive).digest('hex')
  await writeFile(`${output}.sha256`, `${hash}  ${path.basename(output)}\n`)
  console.log(`Packaged ${files.length} files: ${output}`)
  console.log(`SHA256: ${hash}`)
}

main().catch(error => {
  console.error(`Release failed: ${error.message}`)
  process.exitCode = 1
})
