// Run from the repository root after building the distributions.
import assert from 'node:assert/strict'
import { execFileSync, spawn, spawnSync } from 'node:child_process'
import { mkdirSync, existsSync, mkdtempSync, readFileSync, rmSync } from 'node:fs'
import { randomUUID } from 'node:crypto'
import { createServer } from 'node:net'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { once } from 'node:events'
import { setTimeout as sleep } from 'node:timers/promises'

const windows = process.platform === 'win32'
const container = process.argv.includes('--compose')
const format = process.argv.includes('--zip') ? 'zip' : 'tar'
const version = readFileSync('VERSION', 'utf8').trim()
assert.match(version, /^\d+\.\d+\.\d+$/)
const probe = createServer().listen(0, '127.0.0.1')
await once(probe, 'listening')
const port = String(probe.address().port)
await new Promise(resolve => probe.close(resolve))
const url = 'http://127.0.0.1:' + port
const cwd = mkdtempSync(join(tmpdir(), 'shiftplan-'))
const env = { ...process.env, SHIFTPLAN_DATABASE: join(cwd, 'test.db'),
    SHIFTPLAN_PORT: port, SHIFTPLAN_TIME_ZONE: 'Asia/Shanghai' }
const operations = new Set()
let server
const project = 'shiftplan-test-' + randomUUID()
let containerId
let volume
let started = false

function compose(...args) {
    return execFileSync('docker', ['compose', '-f', 'docker-compose.yml', '-p', project, ...args], {
        env: { ...env, SHIFTPLAN_HOST_PORT: port }, encoding: 'utf8', stdio: ['ignore', 'pipe', 'inherit']
    }).trim()
}

function startContainer() {
    if (!started) {
        console.log('Temporary Compose project', project)
        assert.equal(compose('ps', '-aq'), '')
        started = true
        compose('up', '--build', '--wait', '--wait-timeout', '120')
    } else {
        compose('up', '--no-build', '--force-recreate', '--wait', '--wait-timeout', '120')
    }
    const id = compose('ps', '-q', 'shiftplan-server')
    assert.ok(id && id !== containerId)
    const [info] = JSON.parse(execFileSync('docker', ['inspect', id], { encoding: 'utf8' }))
    assert.equal(info.Config.Labels['com.docker.compose.project'], project)
    assert.equal(info.Config.User, '10001:10001')
    assert.equal(info.HostConfig.ReadonlyRootfs, true)
    assert.equal(info.State.Health.Status, 'healthy')
    const data = info.Mounts.find(m => m.Destination === '/data')
    assert.equal(data.Type, 'volume')
    assert.equal(data.RW, true)
    assert.equal(data.Name, project + '_sqlite-data')
    if (volume) assert.equal(data.Name, volume)
    volume = data.Name
    containerId = id
    console.log('Healthy', id.slice(0, 12), info.Config.User, 'read-only root', volume)
}

function exportImage() {
    mkdirSync('build', { recursive: true })
    const tag = 'shiftplan-server:' + version
    const path = 'build/shiftplan-server-' + version + '-image.tar'
    const docker = (...args) => execFileSync('docker', args, { encoding: 'utf8' }).trim()
    const id = docker('inspect', '--format', '{{.Image}}', containerId)
    assert.match(id, /^sha256:[a-f0-9]{64}$/)
    assert.equal(docker('image', 'ls', '-q', tag), '', 'Refusing to overwrite ' + tag)
    docker('tag', id, tag)
    try {
        docker('image', 'save', '-o', path, tag)
        console.log('Exported', tag, id, path)
    } finally {
        docker('image', 'rm', tag)
    }
}

function unpack(name) {
    const dir = name + '/build/distributions'
    const base = name + '-' + version
    const archive = join(dir, base + '.' + format)
    if (!windows && format === 'zip') execFileSync('unzip', ['-q', archive, '-d', cwd])
    else execFileSync('tar', ['-xf', archive, '-C', cwd])
    const bin = join(base, 'bin', name)
    for (const suffix of ['', '.bat']) assert.ok(existsSync(join(cwd, bin + suffix)))
    return windows ? ['cmd.exe', '/d', '/c', bin + '.bat'] : ['./' + bin]
}

async function start([program, ...args]) {
    if (container) return startContainer()
    server = spawn(program, args, { cwd, env, windowsHide: true, stdio: 'inherit' })
    await once(server, 'spawn')
    for (let i = 0; i < 100; i++) {
        assert.equal(server.exitCode, null, 'Server exited during startup')
        const response = await fetch(url + '/health', { signal: AbortSignal.timeout(1000) }).catch(() => null)
        if (response?.ok && (await response.json()).service === 'shiftplan-server') return
        await sleep(200)
    }
    throw Error('Health check timed out')
}

async function stop() {
    if (container) {
        assert.equal(compose('exec', '-T', 'shiftplan-server', 'id', '-u'), '10001')
        compose('exec', '-T', 'shiftplan-server', 'test', '-s', '/data/shiftplan.db')
        compose('stop', 'shiftplan-server')
        return
    }
    if (!server?.pid || server.exitCode !== null || server.signalCode) return
    const closed = once(server, 'exit')
    if (windows) execFileSync('taskkill', ['/PID', String(server.pid), '/T', '/F'])
    else server.kill('SIGTERM')
    await closed
}

try {
    console.log('Testing', version, format, container ? 'Compose' : 'local')
    const launcher = container ? [] : unpack('server')
    const [program, ...prefix] = unpack('client')
    // Arguments are fixed test data or server-generated UUIDs.
    function cli(command, exit = 0, error = '') {
        const args = command ? command.split(' ') : []
        const result = spawnSync(program, [...prefix, '--server', url, '--json', ...args],
            { cwd, env, encoding: 'utf8', timeout: 30000, windowsHide: true })
        if (result.error) throw result.error
        assert.equal(result.status, exit, command + ' ' + result.stderr + result.stdout)
        const label = args.slice(0, 2).join(' ') || 'health'
        if (exit) {
            assert.equal(result.stdout.trim(), '')
            assert.ok(result.stderr.includes(error), result.stderr)
            console.log(label, 'exit', exit, error)
            return
        }
        assert.equal(result.stderr, '')
        const data = JSON.parse(result.stdout)
        if (command) operations.add(label)
        console.log(label, JSON.stringify(data))
        return data
    }

    await start(launcher)
    assert.equal(cli('').status, 'ok')
    cli('employee get invalid-id', 1, 'INVALID_REQUEST')
    for (const [path, options, status, code] of [
        ['unknown', {}, 404, 'RESOURCE_NOT_FOUND'],
        ['employees', { method: 'POST', body: 'invalid' }, 415, 'INVALID_REQUEST'],
        ['shifts', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{bad' }, 400, 'INVALID_REQUEST']
    ]) {
        // Do not carry a pooled connection across a server or container restart.
        const response = await fetch(url + '/api/v1/' + path, {
            ...options, headers: { ...options.headers, Connection: 'close' }, signal: AbortSignal.timeout(5000)
        })
        assert.equal(response.status, status)
        const error = await response.json()
        assert.equal(error.code, code)
        assert.ok(Array.isArray(error.details) && !JSON.stringify(error).includes('com.tevnei'))
        console.log(path, status, code)
    }
    const week = '--week-start 2099-01-05'
    const range = '--from 2099-01-04T16:00:00Z --to 2099-01-04T18:00:00Z'
    const employee = name => cli('employee create --role cook --max-weekly-minutes 120 --name ' + name).id
    const a = employee('Ava'), b = employee('Bo')
    const updated = cli('employee update ' + a + ' --name AvaChen')
    assert.equal(updated.displayName, 'AvaChen')
    assert.deepEqual(cli('employee get ' + a), updated)
    assert.deepEqual(cli('employee list --role cook --active true').map(e => e.id), [a,b].sort())
    const window = id => cli('availability create ' + id + ' ' + range).id
    const w = window(a)
    const edit = 'availability update ' + a + ' ' + w + ' --to '
    const longer = cli(edit + '2099-01-04T19:00:00Z')
    assert.equal(longer.endsAt, '2099-01-04T19:00:00Z')
    assert.deepEqual(cli('availability list ' + a + ' ' + range), [longer])
    const s = cli('shift create --role cook ' + range).id
    const shift = cli('shift update ' + s + ' --headcount 2')
    assert.equal(shift.requiredHeadcount, 2)
    assert.deepEqual(cli('shift list ' + range), [shift])
    assert.deepEqual(cli('shift get ' + s), shift)
    assert.deepEqual(cli('schedule recommend ' + s).candidates.map(c => c.employeeId), [a])
    const list = 'schedule list ' + week
    assert.deepEqual(cli(list), [])
    const job = cli('schedule confirm ' + s + ' ' + a)
    assert.equal(job.employeeId, a)
    const replace = 'schedule replace ' + job.id + ' ' + b
    for (const command of [replace, edit + '2099-01-04T17:00:00Z', 'employee update ' + a + ' --clear-roles',
        'shift update ' + s + ' --role baker', 'availability delete ' + a + ' ' + w]) {
        cli(command, 4, 'SCHEDULING_CONFLICT')
    }
    cli('employee delete ' + a, 4, 'RESOURCE_IN_USE')
    cli('shift delete ' + s, 4, 'RESOURCE_IN_USE')
    assert.deepEqual(cli(list), [job])
    window(b)
    const changed = { ...job, employeeId: b }
    assert.deepEqual(cli(replace), changed)
    await stop()
    cli('employee list', 5, 'Cannot reach ShiftPlan')
    if (!container) assert.ok(existsSync(env.SHIFTPLAN_DATABASE))
    await start(launcher)
    assert.deepEqual(cli(list + ' --employee ' + b), [changed])
    assert.deepEqual(cli('report weekly-schedule ' + week).shifts, [{ shift, assignments: [changed] }])
    const hours = cli('report weekly-hours ' + week)
    assert.equal(hours.timeZone, env.SHIFTPLAN_TIME_ZONE)
    assert.deepEqual(Object.fromEntries(hours.employees.map(e => [e.employeeId, e.assignedMinutes])), { [a]: 0, [b]: 120 })
    assert.deepEqual(cli('report unfilled-shifts ' + week).shifts.map(s => s.unfilledHeadcount), [1])
    cli('schedule cancel ' + job.id)
    cli('schedule cancel ' + job.id, 3, 'RESOURCE_NOT_FOUND')
    cli('shift update ' + s + ' --headcount 1')
    const responses = await Promise.all([a,b].map(employeeId => fetch(url + '/api/v1/assignments', {
        method: 'POST', headers: { 'Content-Type': 'application/json', Connection: 'close' },
        body: JSON.stringify({ employeeId, shiftId: s }), signal: AbortSignal.timeout(10000)
    })))
    const statuses = responses.map(r => r.status).sort()
    assert.deepEqual(statuses, [201,409])
    assert.equal((await responses.find(r => r.status === 409).json()).code, 'SCHEDULING_CONFLICT')
    const winner = await responses.find(r => r.status === 201).json()
    assert.deepEqual(cli(list), [winner])
    console.log('Concurrent confirmations', statuses)
    cli('schedule cancel ' + winner.id)
    cli('shift delete ' + s)
    cli('availability delete ' + a + ' ' + w)
    for (const id of [a,b]) cli('employee delete ' + id)
    assert.deepEqual(cli('employee list'), [])
    assert.equal(operations.size, 22)
    if (container && process.argv.includes('--export-image')) exportImage()
    console.log('PASS', process.platform, operations.size, 'operations')
} finally {
    try {
        if (!container) await stop()
        else if (started) compose('down', '--volumes', '--rmi', 'local')
    } finally {
        rmSync(cwd, { recursive: true, force: true, maxRetries: 5 })
    }
}
