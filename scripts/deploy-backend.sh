#!/usr/bin/env bash
set -Eeuo pipefail

# 첫 번째 인자: ECR 이미지 태그
IMAGE_TAG="${1:?이미지 태그가 필요합니다}"
FRONTEND_URL="${2:-}"
EXTRA_ENV=()
if [[ -n "$FRONTEND_URL" ]]; then
  [[ "$FRONTEND_URL" =~ ^https://[a-z0-9]+\.cloudfront\.net$ ]] || {
    echo "유효하지 않은 프론트 배포 Origin입니다." >&2
    exit 1
  }
  EXTRA_ENV=(--env "CORS_ALLOWED_ORIGINS=http://localhost:5500,http://127.0.0.1:5500,${FRONTEND_URL}")
fi
REGION="ap-northeast-2"
REGISTRY="967307910041.dkr.ecr.ap-northeast-2.amazonaws.com"
IMAGE="${REGISTRY}/capstone-gallery-dev-backend:${IMAGE_TAG}"
CONTAINER="capstone-backend"
BACKUP="${CONTAINER}-backup-$(date -u +%Y%m%d%H%M%S)-$$"
ENV_FILE="/opt/capstone-gallery/backend.env"
ROLLBACK_NEEDED=0

if [[ ! "$IMAGE_TAG" =~ ^[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,127}$ ]]; then
  echo "유효하지 않은 이미지 태그입니다." >&2
  exit 1
fi

if [[ "$EUID" -ne 0 ]]; then
  echo "root 권한으로 실행하세요." >&2
  exit 1
fi

# 동시에 여러 배포가 실행되는 것을 방지
exec 9>/var/lock/capstone-backend-deploy.lock
flock -n 9 || {
  echo "다른 배포가 진행 중입니다." >&2
  exit 1
}

test -s "$ENV_FILE"
docker inspect "$CONTAINER" >/dev/null

wait_for_health() {
  local attempt
  for attempt in {1..30}; do
    if [[ "$(docker inspect -f '{{.State.Running}}' "$CONTAINER" 2>/dev/null)" == "true" ]] &&
      curl -fsS --max-time 3 http://127.0.0.1:8080/health 2>/dev/null |
        grep -Eq '"status"[[:space:]]*:[[:space:]]*"UP"'; then
      return 0
    fi
    sleep 2
  done
  return 1
}

rollback() {
  echo "배포 실패: 기존 컨테이너로 복구합니다." >&2

  if docker inspect "$BACKUP" >/dev/null 2>&1; then
    if docker inspect "$CONTAINER" >/dev/null 2>&1; then
      docker rm -f "$CONTAINER" >/dev/null || return 1
    fi
    docker rename "$BACKUP" "$CONTAINER" || return 1
  fi

  docker start "$CONTAINER" >/dev/null || return 1
  wait_for_health
}

on_exit() {
  local result=$?
  trap - EXIT

  if [[ "$ROLLBACK_NEEDED" == "1" ]]; then
    if rollback; then
      echo "기존 버전 복구 및 health 확인 완료" >&2
    else
      echo "자동 복구 실패: EC2에서 수동 확인 필요" >&2
      echo "복구용 컨테이너 이름: $BACKUP" >&2
    fi
    result=1
  fi

  exit "$result"
}

trap on_exit EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

# 기존 서버가 정상인지 먼저 확인
wait_for_health || {
  echo "기존 서버가 정상이 아니므로 배포를 중단합니다." >&2
  exit 1
}

# 이미지 다운로드에 실패해도 기존 서버는 계속 실행됨
aws ecr get-login-password --region "$REGION" |
  docker login --username AWS --password-stdin "$REGISTRY"

docker pull "$IMAGE"

echo "배포 이미지: $IMAGE"
echo "복구용 컨테이너: $BACKUP"

ROLLBACK_NEEDED=1
docker stop "$CONTAINER"
docker rename "$CONTAINER" "$BACKUP"

docker run -d \
  --name "$CONTAINER" \
  --restart unless-stopped \
  --log-driver awslogs \
  --log-opt awslogs-region="$REGION" \
  --log-opt awslogs-group="/capstone/dev/backend" \
  --log-opt awslogs-create-group=false \
  --log-opt awslogs-stream="${CONTAINER}-${IMAGE_TAG}-$(date -u +%Y%m%d%H%M%S)-$$" \
  --log-opt mode=non-blocking \
  --log-opt max-buffer-size=4m \
  --env-file "$ENV_FILE" \
  "${EXTRA_ENV[@]}" \
  -p 8080:8080 \
  "$IMAGE"

if ! wait_for_health; then
  echo "새 버전 health 확인 실패" >&2
  exit 1
fi

ROLLBACK_NEEDED=0
echo "배포 성공: $IMAGE"
echo "이전 컨테이너 보관: $BACKUP"
