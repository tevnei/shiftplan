// Local staging and verification only. Publishing is confined to the tag workflow.
import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { copyFileSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'

const version = readFileSync('VERSION', 'utf8').trim()
assert.match(version, /^(0|[1-9]\d*)(\.(0|[1-9]\d*)){2}$/)
const tag = 'v' + version
if (process.env.GITHUB_REF_TYPE === 'tag') {
    assert.equal(process.env.GITHUB_REF_NAME, tag, 'Tag must match VERSION')
}
const sections = readFileSync('CHANGELOG.md', 'utf8').replaceAll('\r\n', '\n').split(/^## /m)
const matches = sections.filter(section => section.startsWith(tag + '\n'))
assert.equal(matches.length, 1, 'Expected exactly one changelog section for ' + tag)
const notes = matches[0].slice(tag.length).trim() + '\n'
assert.ok(notes.trim(), 'Missing release notes')

const output = 'build/release'
const sources = new Map()
for (const module of ['client', 'server']) {
    for (const ext of ['tar', 'zip']) {
        const file = module + '-' + version + '.' + ext
        sources.set(file, join(module, 'build/distributions', file))
    }
}

if (process.argv.includes('--image')) {
    const image = 'shiftplan-server-' + version + '-image.tar'
    sources.set(image, join('build', image))
}

function manifest() {
    return [...sources.keys(), 'RELEASE_NOTES.md'].map(file => {
        const bytes = readFileSync(join(output, file))
        assert.ok(bytes.length, 'Empty asset ' + file)
        return createHash('sha256').update(bytes).digest('hex') + '  ' + file + '\n'
    }).join('')
}

const mode = process.argv[2]
assert.ok(['check', 'stage', 'verify'].includes(mode))
if (mode === 'stage') {
    mkdirSync(output, { recursive: true })
    for (const [file, source] of sources) copyFileSync(source, join(output, file))
    writeFileSync(join(output, 'RELEASE_NOTES.md'), notes)
    writeFileSync(join(output, 'SHA256SUMS.txt'), manifest())
}
if (mode !== 'check') {
    const expected = [...sources.keys(), 'RELEASE_NOTES.md', 'SHA256SUMS.txt']
    assert.deepEqual(readdirSync(output).sort(), expected.sort(), 'Unexpected release contents')
    assert.equal(readFileSync(join(output, 'RELEASE_NOTES.md'), 'utf8'), notes)
    assert.equal(readFileSync(join(output, 'SHA256SUMS.txt'), 'utf8'), manifest())
}
console.log(tag, mode, 'OK')
