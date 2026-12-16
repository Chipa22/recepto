#!/bin/sh
(
  set -eu
  export service_user="$(cat /credentials/name)"
  export service_password="$(cat /credentials/password)"
  psql -v ON_ERROR_STOP=1 --username postgres --dbname postgres <<'SQL'
\getenv service_user service_user
\getenv service_password service_password
CREATE ROLE :"service_user" LOGIN PASSWORD :'service_password';
CREATE DATABASE :"service_user" OWNER :"service_user";
SQL
)
