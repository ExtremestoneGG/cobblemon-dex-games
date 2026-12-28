// Verify the Git index, not the potentially different worktree. No network or Git writes.
import { execFileSync } from 'node:child_process'
import path from 'node:path'
import { createHash } from 'node:crypto'

const git = (...args) => execFileSync('git', args, { maxBuffer: 8 * 1024 * 1024 })
const root = git('rev-parse', '--show-toplevel').toString().trim()
process.chdir(root)
const files = git('ls-files', '--stage', '-z').toString().split('\0').filter(Boolean)
const allowed = [
  /^(?:README\.md|THIRD_PARTY\.md|LICENSE(?:\.md)?|CHANGELOG\.md|CONTRIBUTING\.md|SECURITY\.md|\.gitignore|\.gitattributes|build\.gradle|gradle\.properties|settings\.gradle)$/,
  /^\.github\/(?:workflows\/[\w-]+\.ya?ml|ISSUE_TEMPLATE\/[\w-]+\.(?:ya?ml|md)|[\w-]+\.md)$/,
  /^(?:docs\/[\w/-]+\.md|docs\/images\/(?:dex-island|dexboy|dexds|dex3ds|yellow-dexboy|blue-dexds|purple-dex3ds|creative-(?:dexboy|dexds|dex3ds|bags)|bag-(?:emerald|black|moon)|controls-(?:ds|3ds)|engine-(?:gba|ds|3ds)|azahar|floating-display)\.png|scripts\/[\w-]+\.(?:ps1|mjs|sh))$/,
  /^native\/(?:Cargo\.(?:toml|lock)|src\/[\w/-]+\.rs)$/,
  /^src\/(?:main|test)\/java\/[\w/-]+\.java$/,
  /^src\/main\/resources\/(?:[\w.-]+\.json|data\/cobblegames\/recipe\/console_dye\.json|assets\/cobblegames\/[\w./-]+\.(?:json|png|ogg|txt))$/,
  /^tools\/(?:BlackLink\/(?:Program\.cs|GbaInventory\.cs|CobbleGames\.Black\.csproj|packages\.lock\.json)|licenses\/[\w.-]+\.txt|reference-pins\.txt|Ctr(?:LinkDelay|Video)Probe\.java|kit\.(?:ps1|md)|(?:bags|dexboy|themes|azahar-video)\.mjs|azahar-vk\.inc|azahar-dex\.(?:inc|md))$/
]
const privateText = [
  ['local path', /(?:^|[\s"'\x60=(])(?:[a-z]:[\\/]|\/(?:home|Users|mnt|var|tmp|private|opt)\/|\\\\[a-z0-9_.-]+\\[a-z0-9]+)/im],
  ['email address', /\b[\w.+-]+@[\w.-]+\.[a-z]{2,}\b/i],
  ['possible credential', /(?:-----BEGIN [A-Z ]*PRIVATE KEY-----|(?:gh[pousr]_|github_pat_)[\w]{16,}|AKIA[A-Z0-9]{16}|https?:\/\/[^\s/]+@|Bearer\s+[a-zA-Z0-9_.-]{15,})/i],
  ['player or instance data', /(?:^|\s)(?:--(?:accessToken|username|uuid|gameDir)\s+[^\s]+|[a-zA-Z]+:\/+[^\n]*\/(?:AppData|Documents|Downloads)\/)/i]
]
const paths = new Set()
const links = []
let errors = 0
function fail(file, reason) {
  errors++
  console.error('Blocked | %s | %s', file, reason)
}
const objects = []
for (const entry of files) {
  const [, mode, id, stage, file] = entry.match(/^(\d+) ([0-9a-f]+) (\d)\t([\s\S]+)$/)
  if (!/^100(?:644|755)$/.test(mode) || stage !== '0' || !allowed.some(rule => rule.test(file))) {
    fail(file, 'unapproved file or Git mode')
    continue
  }
  paths.add(file)
  objects.push([id, file])
}
// Read bounded batches, refusing unusually large assets before retrieving their contents.
const sizes = execFileSync('git', ['cat-file', '--batch-check=%(objectsize)'], {
  input: objects.map(([id]) => id + '\n').join('')
}).toString().trim().split('\n')
const safe = objects.filter(([, file], i) => {
  const n = Number(sizes[i])
  if (n > 0 && n <= 1024 * 1024) return true
  fail(file, 'unknown, empty or larger than 1 MiB')
  return false
})
for (let offset = 0; offset < safe.length; offset += 16) {
  const part = safe.slice(offset, offset + 16)
  const bytes = execFileSync('git', ['cat-file', '--batch'], {
    input: part.map(([id]) => id + '\n').join(''), maxBuffer: 17 * 1024 * 1024
  })
  let cursor = 0
  for (const [id, file] of part) {
    const end = bytes.indexOf(10, cursor)
    const [actual, type, len] = bytes.toString('ascii', cursor, end).split(' ')
    if (actual !== id || type !== 'blob') throw new Error('Unexpected Git response')
    const data = bytes.subarray(end + 1, end + 1 + Number(len))
    cursor = end + 2 + Number(len)
    if (file.endsWith('.png') || file.endsWith('.ogg')) {
      const magic = file.endsWith('.png') ? '89504e470d0a1a0a' : '4f676753'
      if (!data.toString('hex', 0, magic.length / 2).startsWith(magic)) fail(file, 'invalid media format')
      continue
    }
    const text = data.toString('utf8').replace(/^\uFEFF/, '')
    if (text.includes('\0') || text.includes('\uFFFD')) fail(file, 'unexpected binary file or encoding')
    // This exact collection contains upstream copyright contacts which must be preserved.
    const reviewedNotices = file === 'tools/licenses/dependencies.txt' &&
      createHash('sha256').update(data).digest('hex') === 'f5949867d15f09a52afdd456682773d747a556d4fa61065d6cbf5b51be018237'
    for (const [reason, rule] of privateText) {
      if (reason === 'email address' && reviewedNotices) continue
      if (rule.test(text)) fail(file, reason)
    }
    if (file.endsWith('.json')) {
      try { JSON.parse(text) } catch { fail(file, 'invalid JSON') }
    }
    if (file.endsWith('.md')) {
      for (const [, target] of text.matchAll(/\]\(([^)\s]+)\)/g)) {
        if (/^(?:https?:|#)/.test(target)) continue
        links.push([file, path.posix.join(path.posix.dirname(file), target.split('#')[0])])
      }
    }
  }
}
for (const [file, target] of links) if (!paths.has(target) && ![...paths].some(f => f.startsWith(target+'/'))) fail(file, 'missing local link ' + target)
if (!paths.has('README.md') || !paths.has('build.gradle')) fail('Git', 'run from the mod repository root')
if (errors) process.exitCode = 1
else console.log('OK | %d files in the Git index. Review history and attribution as well.', paths.size)
