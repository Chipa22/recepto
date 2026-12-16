#!/bin/sh
set -eu
export POSTGRES_PASSWORD="$(cat /credentials/password)"
export JWT_PUBLIC_KEY_PEM="$(cat /verification/public.pem)"
if [ -f /signing/private.pem ]; then
  export JWT_PRIVATE_KEY_PEM="$(cat /signing/private.pem)"
fi
exec "$@"
