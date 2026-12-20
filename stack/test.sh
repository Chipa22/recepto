#!/bin/sh
set -eu
cd "$(dirname "$0")"
dc() {
  docker compose -p kitchen-test --env-file test.env -f compose.yaml -f compose.test.yaml "$@"
}
trap 'dc down' EXIT
dc up --build --wait -d autentigo rajtigo recepto
dc run --rm --no-deps --use-aliases regression
