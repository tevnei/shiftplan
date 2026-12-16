# ShiftPlan v1.0.0 deployment

## Verify the distribution

Use the matching source revision and its `VERSION` file. Download both TARs, both ZIPs, `RELEASE_NOTES.md` and `SHA256SUMS.txt` into one directory from the same trusted release. Verify before extracting. SHA-256 detects corruption. It does not authenticate the publisher.

Linux, from that directory

```sh
sha256sum --check SHA256SUMS.txt
tar -xf server-1.0.0.tar
tar -xf client-1.0.0.tar
```

Windows PowerShell, from that directory

```powershell
$lines = Get-Content SHA256SUMS.txt
foreach ($file in 'server-1.0.0.tar','server-1.0.0.zip','client-1.0.0.tar','client-1.0.0.zip','RELEASE_NOTES.md') {
    $hash = (Get-FileHash -LiteralPath $file -Algorithm SHA256 -ErrorAction Stop).Hash
    if ($lines -notcontains "$hash  $file") { throw "Checksum mismatch for $file" }
}
Expand-Archive server-1.0.0.zip -DestinationPath .
Expand-Archive client-1.0.0.zip -DestinationPath .
```

## Run directly

Set JAVA_HOME to JDK 21. Keep each launcher next to its distribution's lib directory. Use separate terminals for server and client. The standalone server listens on all interfaces and has no authentication. Restrict inbound traffic to trusted hosts.

```sh
mkdir -p "$HOME/shiftplan-data"
export SHIFTPLAN_DATABASE="$HOME/shiftplan-data/shiftplan.db"
export SHIFTPLAN_TIME_ZONE=UTC
./server-1.0.0/bin/server
# Second terminal
./client-1.0.0/bin/client --server http://127.0.0.1:8080
```

```powershell
$data = New-Item -Type Directory -Force "$HOME\shiftplan-data"
$env:SHIFTPLAN_DATABASE = Join-Path $data.FullName 'shiftplan.db'
$env:SHIFTPLAN_TIME_ZONE = 'UTC'
.\server-1.0.0\bin\server.bat
# Second terminal
.\client-1.0.0\bin\client.bat --server http://127.0.0.1:8080
```

For standalone use, `SHIFTPLAN_PORT` defaults to 8080 and accepts 1–65535. Without a database setting, the working directory determines where `shiftplan.db` is created. Use an absolute path outside the application tree. Keep the same IANA time zone across restarts. Run one server per database.

## Compose

Use Docker Engine or Desktop running Linux containers and Compose v2 or newer with `up --wait`. From the matching source root, place only the verified `server-1.0.0.tar` under `server/build/distributions/`. Alternatively build from source with `sh gradlew clean check :server:distTar` or `.\gradlew.bat clean check :server:distTar`. Clean removes module build outputs, so keep downloaded originals elsewhere.

```sh
docker compose -p shiftplan config
docker compose -p shiftplan up --build --wait --wait-timeout 120
docker compose -p shiftplan ps
curl -fsS http://127.0.0.1:8080/health
```

Expected health fields are `status=ok` and `service=shiftplan-server`. This checks HTTP liveness. Verify access to the database with `client employee list` as well. On failure inspect `docker compose -p shiftplan logs shiftplan-server`. The server currently emits SLF4J no-provider warnings. A failed health check alone does not restart a running process.

The image uses a digest-pinned Temurin 21 JRE, UID/GID 10001 and a curl health check. Compose publishes only on loopback. Set `SHIFTPLAN_HOST_PORT` before starting to change the host port. The internal port remains 8080. Compose passes `SHIFTPLAN_TIME_ZONE` with default UTC. The root filesystem is read-only. SQLite writes to `/data/shiftplan.db` on the named volume `shiftplan_sqlite-data`. A bounded executable tmpfs allows the SQLite JDBC native library to load. All Linux capabilities are dropped. Keep the project name stable to reuse the volume.

## Stop, backup and recovery

Use `docker compose -p shiftplan stop` or `docker compose -p shiftplan down` to retain the volume. Do not add `--volumes` for a deployed database. Before changing versions, stop writes and copy the entire data directory, including any WAL and SHM files, to a fresh protected directory outside the repository. For example, in a POSIX shell with the existing container still present

```sh
set -eu
docker compose -p shiftplan stop shiftplan-server
backup=$(mktemp -d "$HOME/shiftplan-backup.XXXXXX")
docker compose -p shiftplan cp shiftplan-server:/data/. "$backup/"
test -s "$backup/shiftplan.db"
echo "$backup"
```

Check the backup using SQLite integrity checks on a copy. Keep the previous verified distribution and its configuration. For rollback, stop the new server, restore the pre-upgrade backup to a separate empty volume with ownership 10001:10001, and use the previous version with that volume. Verify health, employee data and a known weekly schedule before reopening access. Never attach a second running server to the same volume. No automatic schema downgrade is provided.

## Release procedure

1. Update the plain three-part number in `VERSION` and add exactly one nonempty matching `## vX.Y.Z` section to `CHANGELOG.md`. Review changes and the Docker base digest.
2. Run `sh gradlew clean check build :client:installDist :server:installDist`. Use Node 24, tar and unzip on Linux, or Node 24 and Windows tar. Run `node --test scripts/release.test.mjs`, `node scripts/acceptance.mjs`, `node scripts/acceptance.mjs --zip` and `node scripts/acceptance.mjs --compose`. The last command creates a random isolated project, stops and recreates its container and removes only its own disposable resources.
3. Run `node scripts/release.mjs stage` then `node scripts/release.mjs verify`. Review the six files in `build/release/`. This is local preparation only.
4. Require the **ShiftPlan quality gates** check in repository rules, restrict tag creation to authorized maintainers and confirm the target commit is reviewed. Only a push of a matching tag such as `v1.0.0` triggers publication. Manual workflow dispatch cannot publish. Check the tag does not already have a release.
5. Both CI platforms run the gates and exercise both archive formats. Linux also verifies Compose. The release job downloads the Linux build's verified files, rechecks their manifest and publishes them with the matching changelog section and `--verify-tag`. Only this job has repository write permissions. No image registry push is configured.
