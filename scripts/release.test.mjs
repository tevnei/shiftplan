import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { appendFileSync, mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'
import { test } from 'node:test'

test('release gates reject mismatched tags, missing notes, incomplete or corrupted packages', t => {
    const cwd = mkdtempSync(join(tmpdir(), 'shiftplan-release-'))
    t.after(() => rmSync(cwd, { recursive: true, force: true }))
    function run(mode, tag = 'v1.0.0', ...flags) {
        const result = spawnSync(process.execPath, [resolve('scripts/release.mjs'), mode, ...flags], {
            cwd, encoding: 'utf8',
            env: { ...process.env, GITHUB_REF_TYPE: 'tag', GITHUB_REF_NAME: tag }
        })
        if (result.error) throw result.error
        return result
    }
    writeFileSync(join(cwd, 'VERSION'), '1.0.0\r\n')
    const changelog = join(cwd, 'CHANGELOG.md')
    writeFileSync(changelog, '## v1.0.0\n')
    assert.match(run('check').stderr, /Missing release notes/)
    writeFileSync(changelog, '## v1.0.0\r\n\r\nTest notes\r\n')
    assert.match(run('check', 'v1.0.1').stderr, /Tag must match VERSION/)
    assert.match(run('stage').stderr, /ENOENT/)
    for (const module of ['server', 'client']) {
        const dir = join(cwd, module, 'build/distributions')
        mkdirSync(dir, { recursive: true })
        for (const ext of ['tar', 'zip']) writeFileSync(join(dir, module + '-1.0.0.' + ext), module + ext)
    }
    assert.equal(run('stage').status, 0)
    assert.equal(run('verify').status, 0)
    appendFileSync(join(cwd, 'build/release/server-1.0.0.zip'), 'changed')
    assert.equal(run('verify').status, 1)
    const image = 'shiftplan-server-1.0.0-image.tar'
    assert.equal(run('stage', undefined, '--image').status, 1)
    writeFileSync(join(cwd, 'build', image), 'fixture')
    assert.equal(run('stage', undefined, '--image').status, 0)
    assert.equal(run('verify', undefined, '--image').status, 0)
    appendFileSync(join(cwd, 'build/release', image), 'changed')
    assert.equal(run('verify', undefined, '--image').status, 1)
})
