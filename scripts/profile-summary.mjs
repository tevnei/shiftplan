import { execFileSync } from 'node:child_process'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'

for (const name of process.argv.slice(2)) {
    const prefix = '.gradle/profiles/' + name
    const rows = readFileSync(prefix + '.csv', 'utf8').trim().split(/\r?\n/).slice(1).map(line => line.split(','))
    console.log(name)
    for (const label of ['domain', 'sqlite', 'service']) {
        const times = rows.filter(r => r[1] === label).map(r => Number(r[3]) / Number(r[2]) / 1e6).sort((a,b) => a-b)
        console.log(label, 'median ms/call', times[Math.floor(times.length / 2)])
    }
    const jfr = join(process.env.JAVA_HOME, 'bin', process.platform === 'win32' ? 'jfr.exe' : 'jfr')
    const raw = execFileSync(jfr, ['print', '--json', '--events', 'jdk.ExecutionSample', '--stack-depth', '64',
        prefix + '.jfr'], { maxBuffer: 256 * 1024 * 1024 })
    const events = JSON.parse(raw).recording.events
    const counts = new Map()
    for (const event of events) {
        const frames = event.values.stackTrace?.frames ?? []
        const names = frames.map(f => f.method.type.name.replaceAll('/', '.') + '.' + f.method.name)
        const top = names.find(n => n.startsWith('com.tevnei.shiftplan.')) ?? 'other'
        counts.set(top, (counts.get(top) ?? 0) + 1)
    }
    console.log('Execution samples', events.length, 'by nearest project frame')
    for (const [frame, n] of [...counts].sort((a,b) => b[1]-a[1])) console.log(n, frame)
}
