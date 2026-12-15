// Run from the repository root after building both distTar archives.
import assert from 'node:assert/strict'
import { execFileSync, spawn, spawnSync } from 'node:child_process'
import { existsSync, mkdtempSync, readdirSync, rmSync } from 'node:fs'
import { createServer } from 'node:net'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { once } from 'node:events'
import { setTimeout as sleep } from 'node:timers/promises'

const windows = process.platform === 'win32'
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

function unpack(name) {
    const dir = name + '/build/distributions'
    const archives = readdirSync(dir).filter(file => file.endsWith('.tar'))
    assert.equal(archives.length, 1, 'Run a clean build first')
    execFileSync('tar', ['-xf', join(dir, archives[0]), '-C', cwd])
    const bin = join(archives[0].slice(0, -4), 'bin', name)
    for (const suffix of ['', '.bat']) assert.ok(existsSync(join(cwd, bin + suffix)))
    return windows ? ['cmd.exe', '/d', '/c', bin + '.bat'] : ['./' + bin]
}

async function start([program, ...args]) {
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
    if (!server?.pid || server.exitCode !== null || server.signalCode) return
    const closed = once(server, 'exit')
    if (windows) execFileSync('taskkill', ['/PID', String(server.pid), '/T', '/F'])
    else server.kill('SIGTERM')
    await closed
}

try {
    const launcher = unpack('server')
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
        const response = await fetch(url + '/api/v1/' + path, { ...options, signal: AbortSignal.timeout(5000) })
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
    assert.ok(existsSync(env.SHIFTPLAN_DATABASE))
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
        method: 'POST', headers: { 'Content-Type': 'application/json' },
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
    console.log('PASS', process.platform, operations.size, 'operations')
} finally {
    await stop()
    rmSync(cwd, { recursive: true, force: true, maxRetries: 5 })
}
