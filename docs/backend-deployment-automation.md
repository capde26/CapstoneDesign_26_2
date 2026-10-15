# 백엔드 자동 배포 및 복구

## 구성과 실행 조건

- 배포 워크플로: `.github/workflows/backend-deploy.yml`
- 배포 스크립트: `scripts/deploy-backend.sh`
- develop 대상 PR에서는 Java 21 백엔드 테스트만 실행한다.
- develop에 `backend/**`, 배포 스크립트 또는 배포 워크플로 변경이 들어오면 테스트 후 실제 개발 서버를 배포한다.
- 문서만 수정한 커밋은 배포하지 않는다. 프론트 배포도 이 워크플로의 범위에 포함되지 않는다.
- 최초 실행은 PR #62 병합으로 시작했다. 기본 브랜치 main을 변경하거나 workflow_dispatch를 추가하지 않았다.
- 실패한 실행을 다시 시도하려면 원인을 해결한 뒤 해당 Actions 실행의 Re-run jobs를 사용한다. 재실행은 해당 실행의 커밋을 다시 배포하므로, 최신 develop을 배포하려는 경우 커밋을 먼저 확인한다.

## 권한과 환경변수

GitHub OIDC로 `capstone-gallery-dev-github-deploy` 역할을 사용한다.
신뢰 정책은 다음 subject와 `aud=sts.amazonaws.com`을 요구한다.

```text
repo:capde26@332489357/CapstoneDesign_26_2@1376827169:ref:refs/heads/develop
```

GitHub 저장소 변수는 `AWS_ROLE_ARN`, `AWS_REGION`, `ECR_REPOSITORY`, `EC2_INSTANCE_ID`이다.
장기 Access Key를 GitHub에 저장하지 않는다. 실행 권한은 백엔드 ECR 저장소와
EC2 `i-0ebb1f1ed7e5d9e24`의 `AWS-RunShellScript` 명령에 한정한다.
SSM 셸 실행 권한은 해당 인스턴스에서 root 명령을 실행할 수 있으므로 develop 변경 권한을 관리한다.

컨테이너 환경변수는 EC2의 `/opt/capstone-gallery/backend.env`를 사용한다.
파일 원문이나 토큰을 Actions 출력에 남기지 않는다.
로컬 IAM 사용자에게 SSM SendCommand 권한이 없어도 배포 역할로 자동 배포할 수 있다.

## 배포 순서

1. Java 21에서 백엔드 테스트 실행
2. GitHub OIDC 인증 후 ECR 로그인
3. linux/amd64 이미지 빌드 및 ECR 업로드
4. SSM으로 저장소의 배포 스크립트를 EC2 임시 파일로 전달
5. 기존 서비스 health 확인 후 새 이미지 다운로드
6. 기존 컨테이너 정지 및 고유한 백업 이름으로 변경
7. 새 이미지를 `capstone-backend`, `8080:8080`, `unless-stopped`로 실행
8. 로컬 `/health`의 `status=UP` 확인 후 성공 처리

태그는 `sha-<전체 커밋 SHA>-<run ID>-<run attempt>` 형식이다.
ECR의 IMMUTABLE 설정을 유지하며 재실행마다 새 태그를 사용한다.
GitHub concurrency와 EC2의 flock으로 동시 배포를 방지한다. 실행 중인 배포를 자동 취소하지 않는다.
컨테이너 교체 동안 짧은 중단이 발생하며 무중단 배포는 아니다.

## 자동 복구

교체 시작 이후 명령 실패 또는 새 버전 health 실패 시 실패한 새 컨테이너를 제거하고,
보관한 기존 컨테이너를 원래 이름으로 복구한 뒤 재시작한다. 기존 이미지와 컨테이너 환경설정이 유지된다.
복구 health도 확인한다. 복구에 성공해도 새 버전 배포는 실패했으므로 Actions는 실패로 표시한다.
이미지 다운로드 실패는 기존 서비스를 중지하기 전에 종료된다.

복구 범위는 컨테이너이며 S3·DynamoDB 데이터 변경은 되돌리지 않는다.
호스트 장애, 강제 종료(SIGKILL), Docker 장애 등에는 EXIT trap 실행을 보장할 수 없다.
GitHub 대기 시간이 초과돼도 원격 SSM 실행이 남아 있을 수 있으므로 재배포 전에 상태를 확인한다.

## 수동 복구

Session Manager로 접속해 현재 서비스와 백업 컨테이너를 확인한다.

```bash
sudo docker ps -a --filter name=capstone-backend
sudo docker inspect capstone-backend --format 'image={{.Config.Image}} status={{.State.Status}}'
```

Actions 배포 출력의 `이전 컨테이너 보관:`에 기록된 이름과 이미지 버전을 확인한다.
선택한 백업 이름을 `BACKUP_NAME`에 넣은 뒤 아래 명령을 한 줄씩 실행한다.
오류가 나면 다음 명령을 실행하지 않고 현재 컨테이너 이름과 실행 상태부터 확인한다.
자동 배포/검증이 실행 중이지 않을 때 진행한다.

```bash
BACKUP_NAME='확인한-백업-컨테이너-이름'
sudo docker inspect "$BACKUP_NAME" --format 'image={{.Config.Image}} status={{.State.Status}}'
sudo docker stop capstone-backend
sudo docker rename capstone-backend "capstone-backend-failed-$(date -u +%Y%m%d%H%M%S)"
sudo docker rename "$BACKUP_NAME" capstone-backend
sudo docker start capstone-backend
```

Spring Boot 기동을 기다린 뒤 로컬과 외부 경로를 확인한다.

```bash
curl -i http://127.0.0.1:8080/health
curl -i https://joj8q9j5ee.execute-api.ap-northeast-2.amazonaws.com/health
```

최소 한 개의 정상 복구용 컨테이너/이미지를 유지한다.
백업은 자동 삭제하지 않으므로 디스크 사용량을 주기적으로 확인하고, 검증한 불필요한 백업만 정리한다.

## 격리된 복구 검증

- 워크플로: `.github/workflows/backend-rollback-check.yml`
- 스크립트: `scripts/verify-backend-rollback.sh`
- 해당 검증 파일을 develop에 반영할 때 실행한다. PR에서는 문법 검사만 실행한다.
- 일반 배포와 동일한 concurrency 그룹 및 EC2 잠금을 사용한다.
- 실제 서비스 이미지로 테스트 컨테이너를 만들되, 127.0.0.1:18080에만 연결하고 메모리를 512MiB로 제한한다.
- 실제 AWS 자격증명 대신 더미 값과 사용하지 않는 리소스 이름으로 health만 확인한다.
- 배포 스크립트 복사본의 컨테이너 이름·환경파일·잠금·포트·메모리 제한만 테스트용으로 바꾼다. 복구 로직은 바꾸지 않는다.
- 새 컨테이너에 잘못된 SERVER_PORT를 주어 health 실패를 발생시킨다.
- 배포 종료 코드 1, 복구 메시지, 기존 테스트 컨테이너 ID와 health 복원을 확인한다.
- 서비스 컨테이너 ID가 변경되지 않았고 8080 health가 정상인지 확인한다.
- 완료 시 테스트 컨테이너와 임시 파일을 제거한다.

이 검증은 실제 EC2 Docker에서 잘못된 포트 설정에 대한 복구 경로를 검증한다.
호스트 장애나 모든 종류의 배포 실패를 검증하는 것은 아니다.

## 실행 기록

2026-10-15 최초 자동 배포:

- [Actions 실행 38683183435](https://github.com/capde26/CapstoneDesign_26_2/actions/runs/38683183435): 테스트·OIDC·ECR 업로드·SSM 배포 성공
- 배포 커밋: `87c599c36ec2880d715a880fcbc6b8f6358c7817`
- 이미지 태그: `sha-87c599c36ec2880d715a880fcbc6b8f6358c7817-38683183435-1`
- 보관 컨테이너: `capstone-backend-backup-20261015044846-573409`
- 외부 API `/health`: HTTP 200, `{"status":"UP"}` 확인

2026-10-15 격리된 복구 검증:

- [Actions 실행 38684239618](https://github.com/capde26/CapstoneDesign_26_2/actions/runs/38684239618): 성공
- SSM 명령 ID: `a675499d-604a-4bb8-931f-f3e9b0ad8bd4`
- 잘못된 SERVER_PORT로 새 테스트 컨테이너의 health 실패 발생 확인
- 배포 스크립트 종료 코드 1, 기존 테스트 컨테이너 ID 복원 및 health 정상 확인
- `ROLLBACK_CHECK_PASSED` 출력 확인, 테스트 자원 정리 성공
- 실제 서비스 이미지 유지, `running / unless-stopped`, 로컬 및 외부 health HTTP 200 확인
- 서비스용 8080 컨테이너를 의도적으로 실패시키거나 교체하지 않고 동일 복구 로직을 검증했다.

