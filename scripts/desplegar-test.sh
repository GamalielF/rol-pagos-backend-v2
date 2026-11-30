#!/usr/bin/env bash
# =====================================================================================================
# Despliegue MANUAL del backend de SIRPA en el servidor de PRUEBAS (no es producción).
#
# Uso, en el servidor, desde la carpeta del repositorio ya actualizada (git pull):
#     DOMINIO=<dominio-del-servidor-de-pruebas> ./scripts/desplegar-test.sh
#
# Las credenciales de Vault NO se escriben en la línea de comandos ni en Git: se leen de un archivo del servidor
# (por defecto /opt/sirpa/backend-test.env, permisos 600) con estas tres líneas:
#     VAULT_URI=https://...
#     VAULT_ROLE_ID=...
#     VAULT_SECRET_ID=...
# Todo lo demás (base de datos, AD, correo, CORS, clave JWT) la aplicación lo lee del Vault con el perfil test.
#
# Variables (solo DOMINIO es obligatoria):
#   DOMINIO    dominio público del servidor de pruebas, sin https://
#   SERVICIO   nombre del servicio = contexto del Vault (secret/coacsanjose/<SERVICIO>). Por defecto rrhh-roll-administration
#   RUTA       ruta pública del backend. Por defecto /rrhh-roll-administration (el front la usa: no cambiarla sin él)
#   SECRETOS   archivo con las credenciales de Vault. Por defecto /opt/sirpa/backend-test.env
#   RED        red de Docker del proxy (Traefik). Por defecto proxy-network
#   PUERTO     opcional: publica el backend en ese puerto del servidor, si el proxy de TI no es Traefik
#   IMAGEN     opcional: imagen YA publicada en el repositorio de la cooperativa, por ejemplo
#              coacsanjoseldta/apps-coacsanjose:sirpa-backend-v1. Si se indica, se descarga en vez de construir (antes: docker login)
#
# Requiere que ya exista la base: contenedor test-<SERVICIO>-db en la red test-<SERVICIO>-net.
# Si la construcción falla, el contenedor que estaba funcionando NO se toca.
# =====================================================================================================
set -euo pipefail

: "${DOMINIO:?Falta DOMINIO. Ejemplo: DOMINIO=sirpa-test.coopsanjose.fin.ec ./scripts/desplegar-test.sh}"
SERVICIO="${SERVICIO:-rrhh-roll-administration}"
RUTA="${RUTA:-/rrhh-roll-administration}"
SECRETOS="${SECRETOS:-/opt/sirpa/backend-test.env}"
RED="${RED:-proxy-network}"
PUERTO="${PUERTO:-}"
CONTENEDOR="test-$SERVICIO-app"
IMAGEN="${IMAGEN:-}"
RED_DB="test-$SERVICIO-net"
VOLUMEN="test-$SERVICIO-roles"

cd "$(dirname "$0")/.."

# --- Comprobaciones antes de tocar nada ---
[ -r "$SECRETOS" ] || { echo "ERROR: no se puede leer $SECRETOS (vea el encabezado de este script)"; exit 1; }
for v in VAULT_URI VAULT_ROLE_ID VAULT_SECRET_ID; do
  grep -q "^$v=." "$SECRETOS" || { echo "ERROR: falta $v en $SECRETOS"; exit 1; }
done
for r in "$RED" "$RED_DB"; do
  docker network inspect "$r" >/dev/null 2>&1 || { echo "ERROR: no existe la red de Docker '$r'"; exit 1; }
done
docker inspect "test-$SERVICIO-db" >/dev/null 2>&1 || { echo "ERROR: no existe el contenedor de base test-$SERVICIO-db"; exit 1; }

if [ -n "$IMAGEN" ]; then
  echo "== 1/4 Descargando la imagen publicada $IMAGEN"
  docker pull "$IMAGEN"
else
  IMAGEN="app/$SERVICIO:test"
  echo "== 1/4 Construyendo la imagen (incluye compilar con Maven; tarda unos minutos)"
  docker build -t "$IMAGEN" .
fi

echo "== 2/4 Reemplazando el contenedor $CONTENEDOR"
docker rm -f "$CONTENEDOR" >/dev/null 2>&1 || true
# El contenedor queda en DOS redes; traefik.docker.network evita que Traefik elija la de la base (daría 504).
docker create \
  --name "$CONTENEDOR" \
  --restart always \
  --network "$RED" \
  ${PUERTO:+-p "$PUERTO:8080"} \
  -v "$VOLUMEN:/datos/roles-pago" \
  --env-file "$SECRETOS" \
  -e SPRING_APPLICATION_NAME="$SERVICIO" \
  -e SPRING_PROFILES_ACTIVE=test \
  -e SERVER_SERVLET_CONTEXT_PATH="$RUTA" \
  --label "traefik.enable=true" \
  --label "traefik.docker.network=$RED" \
  --label "traefik.http.routers.$CONTENEDOR.rule=Host(\`$DOMINIO\`) && PathPrefix(\`$RUTA\`)" \
  --label "traefik.http.routers.$CONTENEDOR.entrypoints=websecure" \
  --label "traefik.http.routers.$CONTENEDOR.tls=true" \
  --label "traefik.http.services.$CONTENEDOR.loadbalancer.server.port=8080" \
  "$IMAGEN" >/dev/null

# La red de la base se une ANTES de arrancar: Flyway la necesita desde el primer segundo
docker network connect "$RED_DB" "$CONTENEDOR"

echo "== 3/4 Arrancando (Flyway aplica las migraciones pendientes)"
docker start "$CONTENEDOR" >/dev/null

echo "== 4/4 Esperando a que termine de arrancar (máximo 3 minutos)"
for _ in $(seq 1 36); do
  sleep 5
  REG="$(docker logs "$CONTENEDOR" 2>&1)"
  if grep -q "APPLICATION FAILED TO START\|Application run failed" <<<"$REG"; then
    echo "ERROR: el backend no arrancó. Últimos registros:"; docker logs --tail 40 "$CONTENEDOR"; exit 1
  fi
  if grep -q "Started RolPagosBackendFinalApplication" <<<"$REG"; then
    grep -E "Successfully applied|Schema .* is up to date|Started RolPagos" <<<"$REG" | tail -3
    echo "OK: backend arriba. Compruebe: https://$DOMINIO$RUTA/actuator/health"
    docker image prune -f >/dev/null
    exit 0
  fi
done
echo "AVISO: no terminó de arrancar en 3 minutos. Revise: docker logs -f $CONTENEDOR"; exit 1
