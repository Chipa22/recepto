#!/bin/sh
set -eu
umask 077
cd "$(dirname "$0")"
base=${BACKUP_DIR:-/var/backups/kitchen}
case "$base" in /*) ;; *) echo "Absolute backup path required" >&2; exit 1 ;; esac
mkdir -p "$base"
stamp=$(date -u +%Y%m%dT%H%M%SZ)
tmp=$(mktemp -d "$base/.partial.XXXXXXXX")
trap 'echo "Backup incomplete: $tmp" >&2' EXIT
for item in auth-db:autentigo rights-db:rajtigo recipe-db:recepto; do
  service=${item%:*}
  db=${item#*:}
  docker compose exec -T "$service" pg_dump -U postgres -Fc -d "$db" > "$tmp/$db.dump"
  docker compose exec -T "$service" pg_restore --file=/dev/null < "$tmp/$db.dump"
done
(cd "$tmp" && sha256sum ./*.dump > SHA256SUMS)
mv -T "$tmp" "$base/$stamp"
trap - EXIT
echo "Backup completed: $base/$stamp"
