# 백엔드 개발 환경 배포

## 배포 구성

- 리전: ap-northeast-2
- EC2: i-0ebb1f1ed7e5d9e24
- 접속: AWS 콘솔의 EC2 Session Manager
- IAM 역할: capstone-gallery-dev-backend
- 마지막 배포 확인 이미지(2026-10-09): 967307910041.dkr.ecr.ap-northeast-2.amazonaws.com/capstone-gallery-dev-backend:folder-list-fix-20261009-f204c3b
- 컨테이너: capstone-backend
- 포트: 8080
- 환경변수 파일: /opt/capstone-gallery/backend.env
- 재시작 정책: unless-stopped

## 상태 확인

Session Manager로 접속한 EC2 터미널에서 실행한다.

```bash
sudo docker ps -a --filter name=capstone-backend
sudo docker logs --tail 80 capstone-backend
curl -i http://localhost:8080/health
```

정상 상태에서는 /health가 {"status":"UP"}을 반환한다.

## 재시작

```bash
sudo docker restart capstone-backend
sudo docker logs --tail 80 capstone-backend
```

Spring Boot 시작 완료 후 상태를 확인한다.

```bash
curl -i http://localhost:8080/health
```

## 검증 완료

- Session Manager 접속
- Docker 실행 및 부팅 시 자동 시작
- ECR 이미지 다운로드와 컨테이너 실행
- 컨테이너 재시작 후 /health 정상 응답
- EC2 IAM 역할 확인
- unless-stopped 재시작 정책 확인

## 애플리케이션의 S3·DynamoDB 접근 검증

2026-10-09에 S3·DynamoDB 기능을 포함한 백엔드를 EC2에 배포하고,
8080 포트의 `/health`에서 HTTP 200과 `{"status":"UP"}` 응답을 확인했다.
2026-10-15에는 작업자가 API Gateway에 연결된 로컬 프론트엔드에서
Cognito 계정으로 로그인해 다음 동작의 성공을 확인했다.
mock 모드는 사용하지 않았다.

| 검증 동작 | 확인 결과 |
| --- | --- |
| 내 폴더에 테스트 JPG 업로드 | 애플리케이션의 사진 메타데이터 저장·업로드 완료 처리와 Presigned PUT URL을 통한 S3 업로드 성공 |
| 업로드 후 페이지 새로고침 | DynamoDB에서 사진 메타데이터를 다시 조회해 목록 표시 성공 |
| 사진 상세 열기 | 사진 상세 정보 조회와 Presigned GET URL을 통한 S3 이미지 표시 성공 |
| 다운로드 버튼 클릭 | 사진이 웹에서 열리는 것을 확인했으며, 파일로 저장하는 동작은 별도 후속 작업 |

위 결과는 작업자가 수행한 실제 애플리케이션 동작 확인에 근거한다.
EC2 역할 확인이나 CLI의 `head-object` 성공만으로 애플리케이션 접근 성공을
판정하지 않았다. Presigned URL을 사용한 파일 전송은 브라우저와 S3 사이에서
이루어지며, 백엔드 EC2 역할의 권한으로 서명된다.

만료된 PENDING 사진을 정리할 때 필요한 `s3:DeleteObject`와
`dynamodb:DeleteItem`을 EC2 역할에 콘솔로 추가했다.
동일한 권한을 `infra/terraform/iam.tf`에도 반영했다.
S3 권한은 사진 버킷의 객체에, DynamoDB 삭제 권한은 사진 테이블에 한정한다.

## 후속 작업

- 다운로드용 응답을 파일로 저장하도록 애플리케이션 동작 개선
  (현재 사진은 웹에서 열리며, 파일 저장 성공으로 기록하지 않음)
- 배포 확인용 8081 포트 후보 컨테이너의 잔존 여부 확인 및 정리

## Terraform 관리 참고

기존 EC2의 Launch Template 참조 버전은 "2"로 고정했다.
버전을 변경할 때는 terraform plan에서 EC2 교체 여부를 확인한다.

이번 검증 결과 정리에서는 AWS 상태를 변경하는 `terraform apply`를 실행하지 않았다.
향후 적용 전에는 콘솔에서 변경한 IAM 정책과 Terraform 코드의 차이를
`terraform plan`으로 확인한다.


## 2026-10-15 최신 백엔드 배포 및 통합 검증

### 배포
- 배포 기준 커밋: `982497b` (develop)
- ECR 이미지 태그: `develop-982497b`
- 8081 테스트 컨테이너의 health 응답 확인 후 8080 서비스 교체
- 서비스 컨테이너: `capstone-backend`
- 재시작 정책: `unless-stopped`
- 교체 후 `/health`: HTTP 200, `{"status":"UP"}` 확인
- 이전 서비스 컨테이너는 복구용으로 보관

### 실제 프론트 연동 검증
localhost:5500에서 실제 계정으로 로그인하여 확인했다.

- JPG 업로드 성공
- 새로고침 후 사진 목록 유지
- 상세 이미지 조회 성공
- 공개 범위 변경 후 새로고침해도 유지
- 테스트 사진 삭제 후 새로고침해도 삭제 상태 유지
- 파일 다운로드 성공

### 프론트 빌드
- Vite의 `build.target`을 `es2022`로 설정
- 최상위 await로 발생하던 빌드 오류 해소
- `npm run build` 성공