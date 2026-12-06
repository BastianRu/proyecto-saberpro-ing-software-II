#!/usr/bin/env bash
# Verifica que ningún archivo versionado contenga secretos escritos (SCRUM-63).
# Uso: scripts/verificar-secretos.sh        (sale con código 1 si encuentra algo)
set -u
cd "$(git rev-parse --show-toplevel)"
fail=0

# 1) Valores por defecto conocidos de secretos (fuera de pruebas y de este script)
if git grep -n -E 'dev-secret|AUTH_TOKEN_SECRET:-[^?]|RABBITMQ_PASSWORD:-|\$\{AUTH_TOKEN_SECRET:[^}?]|\$\{RABBITMQ_PASSWORD:[^}?]' \
     -- . ':!*/src/test/*' ':!scripts/verificar-secretos.sh' ':!docs/adr/*' ':!*.md'; then
  echo "ERROR: hay un secreto con valor por defecto escrito (ver líneas arriba)."; fail=1
fi

# 2) Archivos que no deben versionarse
if git ls-files | grep -E '(^|/)\.env$|\.(pem|key|p12|jks)$|(^|/)credentials'; then
  echo "ERROR: hay archivos de secretos versionados."; fail=1
fi

[ "$fail" -eq 0 ] && echo "OK: no se encontraron secretos versionados."
exit "$fail"
