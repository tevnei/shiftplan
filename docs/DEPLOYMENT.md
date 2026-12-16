# ShiftPlan v1.0.1 deployment

## Verify the distribution

Use the matching source revision and its `VERSION` file. Download both application TARs, both ZIPs, `shiftplan-server-1.0.1-image.tar`, `RELEASE_NOTES.md` and `SHA256SUMS.txt` into one directory from the same trusted release. Verify before extracting. SHA-256 detects corruption. It does not authenticate the publisher.

Linux, from that directory

```sh
sha256sum --check SHA256SUMS.txt
tar -xf server-1.0.1.tar
tar -xf client-1.0.1.tar
```

Windows PowerShell, from that directory

```powershell
$lines = Get-Content SHA256SUMS.txt
foreach ($file in 'server-1.0.1.tar','server-1.0.1.zip','client-1.0.1.tar','client-1.0.1.zip','shiftplan-server-1.0.1-image.tar','RELEASE_NOTES.md') {
    $hash = (Get-FileHash -LiteralPath $file -Algorithm SHA256 -ErrorAction Stop).Hash
    if ($lines -notcontains "$hash  $file") { throw "Checksum mismatch for $file" }
}
Expand-Archive server-1.0.1.zip -DestinationPath .
Expand-Archive client-1.0.1.zip -DestinationPath .
```

## Load the server image

After verifying the manifest, use a Linux container engine on amd64. Check for an existing local tag before loading. This example uses a new persistent volume and binds only to loopback.

```sh
docker load -i shiftplan-server-1.0.1-image.tar
docker run -d --name shiftplan-101 -p 127.0.0.1:8080:8080 --read-only \
  --tmpfs /tmp:rw,exec,nosuid,nodev,size=128m,mode=1777 --cap-drop ALL \
  --security-opt no-new-privileges -v shiftplan-101-data:/data shiftplan-server:1.0.1
docker inspect --format '{{.State.Health.Status}}' shiftplan-101
```

Wait for `healthy` and check `curl -fsS http://127.0.0.1:8080/health`. For upgrades, back up first and inspect existing timestamps. Rows with extended years must be reconciled before use. No migrations or historical corrections run automatically.

## Run directly

Set JAVA_HOME to JDK 21. Keep each launcher next to its distribution's lib directory. Use separate terminals for server and client. The standalone server listens on all interfaces and has no authentication. Restrict inbound traffic to trusted hosts.

```sh
mkdir -p "$HOME/shiftplan-data"
export SHIFTPLAN_DATABASE="$HOME/shiftplan-data/shiftplan.db"
export SHIFTPLAN_TIME_ZONE=UTC
./server-1.0.1/bin/server
# Second terminal
./client-1.0.1/bin/client --server http://127.0.0.1:8080
```

```powershell
$data = New-Item -Type Directory -Force "$HOME\shiftplan-data"
$env:SHIFTPLAN_DATABASE = Join-Path $data.FullName 'shiftplan.db'
$env:SHIFTPLAN_TIME_ZONE = 'UTC'
.\server-1.0.1\bin\server.bat
# Second terminal
.\client-1.0.1\bin\client.bat --server http://127.0.0.1:8080
```

For standalone use, `SHIFTPLAN_PORT` defaults to 8080 and accepts 1–65535. Without a database setting, the working directory determines where `shiftplan.db` is created. Use an absolute path outside the application tree. Keep the same IANA time zone across restarts. Run one server per database.

## Compose

Use Docker Engine or Desktop running Linux containers and Compose v2 or newer with `up --wait`. From the matching source root, place only the verified `server-1.0.1.tar` under `server/build/distributions/`. Alternatively build from source with `sh gradlew clean check :server:distTar` or `.\gradlew.bat clean check :server:distTar`. Clean removes module build outputs, so keep downloaded originals elsewhere.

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

Use a clean staging directory. Preserve earlier outputs elsewhere before staging. Export refuses to replace an existing local version tag. The v1.0.0 audit found that GitHub did not enforce main branch protection. The review and required-check settings below remain release prerequisites to verify separately.

1. Update the plain three-part number in `VERSION` and add exactly one nonempty matching `## vX.Y.Z` section to `CHANGELOG.md`. Review changes and the Docker base digest.
2. Run `sh gradlew clean check build :client:installDist :server:installDist`. Use Node 24, tar and unzip on Linux, or Node 24 and Windows tar. Run `node --test scripts/release.test.mjs`, `node scripts/acceptance.mjs`, `node scripts/acceptance.mjs --zip` and `node scripts/acceptance.mjs --compose --export-image`. The last command creates a random isolated project, stops and recreates its container and removes only its own disposable resources.
3. Run `node scripts/release.mjs stage --image` then `node scripts/release.mjs verify --image`. Review the seven files in `build/release/`. This is local preparation only.
4. Require the **ShiftPlan quality gates** check in repository rules, restrict tag creation to authorized maintainers and confirm the target commit is reviewed. Only a push of a matching tag such as `v1.0.1` triggers publication. Manual workflow dispatch cannot publish. Check the tag does not already have a release.
5. Both CI platforms run the gates and exercise both archive formats. Linux also verifies Compose. The release job downloads the Linux build's verified files, rechecks their manifest and publishes them with the matching changelog section and `--verify-tag`. Only this job has repository write permissions. The job loads the verified Docker archive and checks its version tag before publication. The archive is a GitHub Release asset. No registry access is needed.
