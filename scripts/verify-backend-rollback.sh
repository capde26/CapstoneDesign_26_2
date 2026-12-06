#!/usr/bin/env bash
# Run as root on the backend EC2. Only the isolated test container is replaced.
set -Eeuo pipefail
SOURCE_SCRIPT="${1:?Path to deploy-backend.sh required}"
[[ "$EUID" == 0 ]]
command -v python3 >/dev/null
exec 9>/var/lock/capstone-backend-deploy.lock
flock -n 9 || { echo 'Deployment in progress; retry later.' >&2; exit 1; }

WORK_DIR=$(mktemp -d /tmp/capstone-rollback-check.XXXXXX)
TEST_NAME="capstone-rollback-check-$$"
export WORK_DIR TEST_NAME SOURCE_SCRIPT
SERVICE_ID=$(docker inspect -f '{{.Id}}' capstone-backend)
IMAGE=$(docker inspect -f '{{.Config.Image}}' capstone-backend)
[[ "$IMAGE" == 967307910041.dkr.ecr.ap-northeast-2.amazonaws.com/capstone-gallery-dev-backend:* ]]
TAG="${IMAGE##*:}"

cleanup() {
  local result=$?
  trap - EXIT
  # Names are unique to this test; never remove capstone-backend or its backups.
  while read -r name; do
    case "$name" in
      "$TEST_NAME"|"$TEST_NAME"-backup-*) docker rm -f "$name" >/dev/null || result=1 ;;
    esac
  done < <(docker ps -a --format '{{.Names}}')
  rm -f "/var/lock/${TEST_NAME}.lock"
  rm -rf "$WORK_DIR"
  exit "$result"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

# No production credentials/data are needed for the isolated /health check.
cat > "$WORK_DIR/good.env" <<'ENV'
AWS_REGION=ap-northeast-2
AWS_ACCESS_KEY_ID=rollback-test-not-a-real-key
AWS_SECRET_ACCESS_KEY=rollback-test-not-a-real-secret
AWS_EC2_METADATA_DISABLED=true
S3_BUCKET_NAME=rollback-test-unused-bucket
DYNAMODB_FOLDERS_TABLE_NAME=rollback-test-unused-folders
DYNAMODB_PHOTOS_TABLE_NAME=rollback-test-unused-photos
COGNITO_ISSUER_URI=https://cognito-idp.ap-northeast-2.amazonaws.com/ap-northeast-2_68sgPm4Nm
COGNITO_CLIENT_ID=2vvl64f3947phdo8brqbn6fph4
SERVER_PORT=8080
JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=50
ENV
chmod 600 "$WORK_DIR/good.env"
# Wrong port makes the NEW container fail the deployed health check.
sed 's/^SERVER_PORT=8080$/SERVER_PORT=18081/' "$WORK_DIR/good.env" > "$WORK_DIR/bad.env"
chmod 600 "$WORK_DIR/bad.env"

python3 - <<'PY'
import os
from pathlib import Path
root = Path(os.environ['WORK_DIR'])
name = os.environ['TEST_NAME']
source = Path(os.environ['SOURCE_SCRIPT']).read_text()
replacements = {
    'CONTAINER="capstone-backend"': f'CONTAINER="{name}"',
    'ENV_FILE="/opt/capstone-gallery/backend.env"': f'ENV_FILE="{root}/bad.env"',
    '/var/lock/capstone-backend-deploy.lock': f'/var/lock/{name}.lock',
    'http://127.0.0.1:8080/health': 'http://127.0.0.1:18080/health',
    '-p 8080:8080': '-p 127.0.0.1:18080:8080',
    'docker run -d': 'docker run -d --memory=512m --memory-swap=512m',
}
for old, new in replacements.items():
    if source.count(old) != 1:
        raise SystemExit(f'Unexpected deployment script layout: {old}')
    source = source.replace(old, new)
(root / 'deploy-under-test.sh').write_text(source)
PY

healthy() {
  curl -fsS --max-time 3 http://127.0.0.1:18080/health 2>/dev/null |
    grep -Eq '"status"[[:space:]]*:[[:space:]]*"UP"'
}
wait_healthy() {
  for attempt in {1..30}; do
    if healthy; then return 0; fi
    sleep 2
  done
  return 1
}

# Docker refuses the bind if another workload already owns this test port.
BASELINE_ID=$(docker run -d --name "$TEST_NAME" \
  --memory=512m --memory-swap=512m \
  --env-file "$WORK_DIR/good.env" \
  -p 127.0.0.1:18080:8080 "$IMAGE")
wait_healthy
printf 'Baseline healthy; container=%s\n' "$BASELINE_ID"

set +e
bash "$WORK_DIR/deploy-under-test.sh" "$TAG" > "$WORK_DIR/result.log" 2>&1
RESULT=$?
set -e
cat "$WORK_DIR/result.log"
[[ "$RESULT" -eq 1 ]]
grep -q '새 버전 health 확인 실패' "$WORK_DIR/result.log"
grep -q '기존 버전 복구 및 health 확인 완료' "$WORK_DIR/result.log"
[[ "$(docker inspect -f '{{.Id}}' "$TEST_NAME")" == "$BASELINE_ID" ]]
wait_healthy
[[ "$(docker inspect -f '{{.Id}}' capstone-backend)" == "$SERVICE_ID" ]]
docker inspect -f 'image={{.Config.Image}} status={{.State.Status}} restart={{.HostConfig.RestartPolicy.Name}}' capstone-backend
curl -fsS --max-time 5 http://127.0.0.1:8080/health
printf '\nROLLBACK_CHECK_PASSED: original test container restored; service container unchanged.\n'
