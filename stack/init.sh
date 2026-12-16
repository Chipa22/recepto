#!/bin/sh
set -eu
umask 077
if [ ! -s /signing/private.pem ]; then
  openssl genpkey -algorithm EC -pkeyopt ec_paramgen_curve:prime256v1 -out /signing/new.pem
  mv /signing/new.pem /signing/private.pem
fi
openssl pkey -in /signing/private.pem -pubout -out /verification/public.pem
for service in autentigo rajtigo recepto; do
  dir="/secrets/$service"
  echo "$service" > "$dir/name"
  for file in "$dir/password" "/admin/$service"; do
    if [ ! -s "$file" ]; then
      openssl rand -hex 32 > "$file.tmp"
      mv "$file.tmp" "$file"
    fi
  done
  chmod 444 "$dir/name" "$dir/password"
done
