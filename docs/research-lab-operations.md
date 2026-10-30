# 격리된 보안 실험 환경과 DynamoDB 감사·복구 준비

이 문서는 이슈 #30의 보안 시나리오를 기존 `dev` 사진첩과 분리해 실행하기 위한 준비 절차다. 실험 환경은 같은 AWS 계정 안의 별도 VPC와 별도 Terraform 상태를 사용한다. 계정 관리자는 두 환경 모두에 접근할 수 있으므로, 이 구성이 별도 AWS 계정 수준의 격리를 제공한다고 표현하지 않는다.

시나리오 A·B·C를 병행할 때의 담당 자원 경계와 후속 Terraform 분리 설계는 [`docs/research-scenario-isolation.md`](research-scenario-isolation.md)를 따른다. 현재 `research` 환경은 업로드·새로고침 후 유지·상세 보기·다운로드·삭제를 확인한 정상 동작 대조군으로 보존한다.

## 격리 경계

`infra/terraform`을 `environment=research`로 실행하면 이름과 참조가 분리된 VPC, NAT, EC2 백엔드, API Gateway, ALB, Cognito 사용자 풀, 프론트엔드, ECR, 사진·감사 S3 버킷, DynamoDB 테이블이 생성된다. 연구용 Terraform 상태 키는 `gallery/research/terraform.tfstate`이며 기존 `gallery/dev/terraform.tfstate`와 다르다. 이미 계정에 생성된 GitHub OIDC Provider는 research 상태에서 새로 만들지 않고 조회해 재사용한다.

`enable_research_data_protection=true`일 때만 연구용 두 DynamoDB 테이블에 PITR과 `NEW_AND_OLD_IMAGES` Streams가 켜진다. CloudTrail에는 두 테이블의 지정된 item API 데이터 이벤트만 추가된다. Streams는 Lambda가 변경 레코드를 감사 버킷 `dynamodb-streams/` 경로로 복사한다. 전달 실패가 반복된 이벤트 배치는 암호화된 SQS 큐에 보관한다. Lambda 역할은 테이블 Stream 읽기, 감사 버킷 쓰기, 실패 큐 전송만 허용하며, 사진첩 백엔드 역할에는 감사 자료 읽기·삭제 권한을 주지 않는다.

SSE-C는 기본적으로 연구 사진 버킷에서도 차단된다. `enable_sse_c_experiment=true`는 연구 데이터 보호 설정이 켜진 `research` 환경에서만 허용되며 사진 버킷의 SSE-C 차단을 해제한다. `dev` 환경에는 이 토글이 영향을 주지 않는다. 실험 후 변수 값을 다시 `false`로 바꾸고 적용해 차단 상태를 복구한다.

## 초기화와 계획 검토

실험용 Terraform 명령은 `dev` backend가 초기화되지 않은 별도 worktree/checkout의 `infra/terraform` 디렉터리에서 실행한다. 개발용 Terraform 디렉터리를 research backend로 재초기화하지 않는다. `.terraform` 메타데이터나 로컬 상태가 남아 있으면 plan이 `dev` 리소스를 교체·삭제 대상으로 해석할 수 있다. `backend-research.hcl`과 `research-lab.tfvars`는 로컬 전용 파일이며 Git에 커밋하지 않는다.

```bash
cp backend-research.hcl.example backend-research.hcl
cp research-lab.tfvars.example research-lab.tfvars
```

`research-lab.tfvars`에서 실제 계정의 겹치지 않는 VPC CIDR과 현재 서울 리전 Amazon Linux 2023 x86_64 AMI ID를 지정한다. `reuse_github_oidc_provider=true`가 계정의 기존 GitHub OIDC Provider를 찾는지 먼저 확인한다. `terraform.tfvars`의 개발 환경 값을 덮어쓰지 않는다.

별도 상태를 초기화하고 계획을 저장한다.

```bash
terraform init -reconfigure -backend-config=backend-research.hcl
terraform plan -var-file=research-lab.tfvars -out=research.tfplan
terraform show research.tfplan
```

계획에서 모든 새 리소스의 이름·태그가 `research`인지, 상태 키가 research인지, 기존 `dev` 리소스의 변경·교체·삭제가 없는지 확인한다. VPC, NAT Gateway, ALB, API Gateway VPC Link, EC2, CloudFront, CloudTrail, DynamoDB Streams/PITR, Lambda와 SQS에 비용이 발생할 수 있으므로 계획을 팀과 검토한 뒤에만 적용한다.

```bash
terraform apply research.tfplan
```

기존 개발 상태로 돌아갈 때는 반드시 별도 백엔드 설정을 다시 지정한다.

```bash
terraform init -reconfigure -backend-config=backend.hcl
```

## 기준 데이터와 권한 확인

1. `terraform output -json frontend`와 `terraform output -json observability`에서 연구용 리소스 이름과 엔드포인트를 확인한다. 출력 전체는 저장소에 커밋하지 않는다.
2. 로컬 프론트 설정은 연구 환경 값을 지정한다. `frontend/js/config.js`는 Git에서 제외되므로 개발 설정을 덮어써도 커밋되지 않는다.

```bash
AWS_REGION=ap-northeast-2 \
FRONTEND_API_URL="$(terraform output -raw backend_api_endpoint)" \
COGNITO_USER_POOL_ID="$(terraform output -raw cognito_user_pool_id)" \
COGNITO_CLIENT_ID="$(terraform output -raw cognito_client_id)" \
node ../../scripts/configure-frontend.mjs
```

3. 연구용 Cognito 사용자 풀에 테스트 계정 세 개를 만들고, 실제 개인정보가 없는 JPG만 업로드한다. 프론트는 localhost에서 실행하고 API 요청은 research API URL을 사용한다.
4. 백엔드 EC2의 환경 파일에는 다음 설정을 연구 환경의 Terraform 출력으로 지정한다. `AWS_ACCESS_KEY_ID`나 `AWS_SECRET_ACCESS_KEY`는 넣지 않는다. EC2 인스턴스 프로파일을 사용한다.

```text
AWS_REGION
S3_BUCKET_NAME
DYNAMODB_FOLDERS_TABLE_NAME
DYNAMODB_PHOTOS_TABLE_NAME
COGNITO_ISSUER_URI
COGNITO_CLIENT_ID
```

5. research 전용 ECR 저장소에 병합된 develop 백엔드 이미지를 배포한다. 기존 Backend Deploy 워크플로와 `scripts/deploy-backend.sh`는 `dev`로 고정되어 있으므로 research EC2에는 그대로 사용하지 않는다. research용 이미지 URI, 환경 파일, CloudWatch 로그 그룹을 확인한 뒤 SSM으로 수동 배포한다.
6. 연구 EC2 역할이 연구 사진 버킷과 연구 테이블만 대상으로 하는지 확인한다. `dev` 테이블·버킷 ARN이 연구 역할 정책에 없어야 한다.
7. 각 사진의 `photoId`, 소유 계정, `visibility`, S3 object key, 업로드 상태를 연구 기록표에 기록한다. 파일 SHA-256은 내려받은 테스트 파일에서 계산한다. 토큰·AWS 자격 증명·전체 Presigned URL은 기록하지 않는다.
8. 기준 상태를 기록한 뒤 업로드·목록·상세·삭제·공개 범위 변경이 연구 환경에서 정상 동작하는지 확인한다.

## DynamoDB 감사 수집 확인

먼저 `aws dynamodb describe-continuous-backups`와 `aws dynamodb describe-table`로 PITR 및 Streams가 두 연구 테이블에서 `ENABLED`이고 `StreamViewType`이 `NEW_AND_OLD_IMAGES`인지 확인한다. CloudTrail의 `get-event-selectors`에서 `ResearchDynamoDBDataEvents`가 연구 폴더·사진 테이블 ARN과 실제 사용할 item API를 선택하는지 확인한다.

테스트 사진 한 건의 `visibility`를 한 번 변경한 뒤 다음 세 기록이 모두 도착하는지 확인한다.

- 애플리케이션 로그: 로그인 주체와 앱의 허용/거부 판단
- CloudTrail: DynamoDB API 작업의 시간·요청자 역할·API 이름·성공/실패
- S3 `dynamodb-streams/` 감사 객체: DynamoDB Streams의 변경 전·후 이미지

CloudTrail 데이터 이벤트는 추가 과금 대상이다. CloudTrail 기록은 API 호출과 요청자 확인에 사용하고, 속성 변경 전후값은 Streams 레코드로 확인한다. DynamoDB Streams는 원본 보존 기간이 24시간이므로 Lambda의 S3 아카이브 전달과 SQS 실패 큐를 매 실험 전에 확인한다. 실패 큐가 비어 있지 않으면 그 실행을 완료로 판정하지 말고 이벤트를 보존·재처리한다. [CloudTrail DynamoDB 데이터 이벤트 문서](https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/logging-using-cloudtrail.html), [DynamoDB Streams 문서](https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/Streams.html)

## 복구 준비와 연습

PITR 복원은 원본 테이블을 덮어쓰지 않고 새 DynamoDB 테이블을 만든다. 따라서 별도의 복구 연습에서 새 이름으로 복구하고, 항목 수·테스트 사진 메타데이터·GSI·태그·IAM·Streams·PITR 설정을 비교한다. 필요한 부가 설정은 복원 테이블에 자동으로 모두 복제되지 않으므로 복구 절차에 재적용 단계를 포함한다. [DynamoDB 테이블 복구 문서](https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/pointintimerecovery_restores.html)

### 다음 복구 리허설

2026-10-29 KST 읽기 전용 확인에서 `capstone-gallery-research-folders`와 `capstone-gallery-research-photos` 모두 PITR `ENABLED`(복구 기간 35일), Streams `NEW_AND_OLD_IMAGES`, 테이블 `ACTIVE`였다. `DescribeTable`의 ItemCount는 0이었지만 이 값은 약 6시간 간격으로 갱신되는 근사치다. 레코드 값은 출력하지 않는 COUNT 전용 Scan으로 확인했을 때 각 테이블에 항목 1개가 있었다. [ItemCount 설명](https://docs.aws.amazon.com/amazondynamodb/latest/APIReference/API_TableDescription.html)

현재 프론트에는 폴더 생성 기능이 없으므로 연구 UI의 기존 내 폴더에 개인정보 없는 임시 JPG 한 장을 추가한다. 사진을 삭제하기 전 `photoId`, S3 object key, 공개 범위, 파일 SHA-256을 안전한 실험 기록에 적고 현재 시각을 KST와 UTC로 함께 기록한다.

그 뒤 해당 임시 사진을 앱에서 삭제해 삭제 동작을 재현하고, 사진 메타데이터가 사라졌는지 확인한다. 복구 지점은 삭제 직전으로 선택한다. `restore-table-to-point-in-time`은 새 테이블을 생성하므로 원본 테이블 이름을 대상으로 사용하지 않는다. 폴더/사진 테이블이 같은 시점의 상태를 가져야 하면 두 테이블 모두 같은 복구 시점으로 별도 복원한다. 복원 테이블은 앱의 환경 변수나 IAM 정책에 연결하지 않고, 콘솔/CLI에서 항목·키·GSI를 읽어 원본 기준 기록과 비교한다.

S3 사진 객체는 DynamoDB PITR에 포함되지 않는다. S3 버전 관리에서 해당 object key의 이전 버전/삭제 마커를 확인하고, 별도로 객체를 복구한 뒤 SHA-256을 비교한다. DynamoDB 복구와 S3 객체 복구를 각각 검증한 후, 임시 복구 테이블과 테스트 데이터를 정리할 때는 보존할 감사 자료를 먼저 확인한다. 복구 테이블 생성과 정리는 과금 및 데이터 변경이 수반되므로 실제 복구를 실행하기 전 새 테이블 이름과 삭제 계획을 확인한다.

S3 버전 관리로 사진 객체의 이전 버전을 보존하고, 백엔드 실행 역할과 복구 담당자 역할을 분리한다. 복구 담당자만 이전 버전 복구 권한을 가지게 한다. 복구 전후 파일 SHA-256, 메타데이터 소유자·공개 범위, API 정상 응답을 비교해 복구 성공을 판정한다. 연구 역할에 `DeleteObjectVersion`을 주지 않는다.

실험은 ① 기준 상태 캡처, ② 단일 설정만 변경, ③ 결과와 로그 보존, ④ 연구 데이터·객체 복구, ⑤ 정상 기능 재검증 순서로 진행한다. 복합 시나리오는 매 단계 후 중단점과 원상 복구를 확인한 다음 다음 단계로 넘어간다. 앱·CloudTrail·Streams 시간은 UTC 기준으로 연결하고, 역할 ARN이 같다는 사실만으로 최종 사용자나 공격자를 특정하지 않는다.

## Research 백엔드 수동 배포

`.github/workflows/research-backend-deploy.yml`은 `develop` 브랜치에서만 수동 실행하는 연구용 배포 워크플로다. `Actions`에서 `Research Backend Deploy`를 선택하고 연구 환경 확인 항목을 체크하면 최신 `develop` 백엔드 이미지를 research ECR에 올린 뒤 SSM으로 연구 EC2에 배포하고 API `/health`를 확인한다. 이 경로는 Terraform이 만든 GitHub OIDC 연구 배포 역할을 사용하므로 개발자 IAM 사용자에게 ECR·SSM 권한을 추가하지 않는다.

워크플로의 리소스 값은 Terraform 연구 환경 출력값이다. 컨테이너 환경 파일에는 리전, 버킷·테이블 이름, Cognito 발급자·클라이언트 ID, CORS Origin만 기록하며 AWS 키는 저장하지 않는다. AWS API 접근은 EC2 인스턴스 프로필을 사용한다. 첫 배포 실패 시 컨테이너 헬스 체크 결과를 보고 기존 컨테이너가 있으면 되돌린다.

## Research 프론트 수동 배포

`.github/workflows/research-frontend-deploy.yml`은 `develop` 브랜치에서 수동 실행한다. 연구 API URL과 연구 Cognito User Pool/Client ID를 빌드 시 주입하고, Terraform이 만든 연구용 GitHub OIDC 프론트 배포 역할로 연구 S3 버킷에 업로드한 뒤 CloudFront 캐시를 무효화한다. 사용자 IAM 권한이나 개발 프론트의 GitHub 변수는 변경하지 않는다.

## 실험 종료

실험 종료 후 SSE-C 토글을 끄고 계획에서 연구 사진 버킷의 차단이 복구되는지 확인한다. 원본·변경 전후 메타데이터·해시·CloudTrail 이벤트·Streams 아카이브·복구 결과를 연구 자료로 보존한다. 연구 리소스 정리 계획은 사진 버전, 감사 버킷 버전, SQS 실패 큐, PITR 복구 테이블과 로그 보존 필요를 먼저 검토한다. Terraform 상태 버킷과 개발 환경 리소스는 삭제 대상에 포함하지 않는다.

## 현재 준비 상태

- [x] dev와 분리된 Terraform 상태 키 예시 제공
- [x] research 전용 변수와 SSE-C 기본 차단 설계
- [x] DynamoDB PITR 및 변경 전후 이미지 Stream 설계
- [x] CloudTrail DynamoDB 데이터 이벤트 범위 지정
- [x] Streams 레코드의 S3 아카이브와 전달 실패 큐 구성
- [x] Terraform 연구 환경 계획 검토 및 승인
- [x] research 환경 실제 적용 및 AWS 설정 확인
- [x] research 백엔드 이미지 배포 및 API 헬스 확인
- [x] research 프론트 배포 및 브라우저 로그인·API 연동 확인
- [x] research 테스트 사진 업로드·목록 유지·상세·다운로드·삭제 확인
- [x] DynamoDB 변경 감사 적재 및 CloudTrail 데이터 이벤트 확인
- [x] research DynamoDB 두 테이블의 PITR·NEW_AND_OLD_IMAGES Streams 활성 상태 확인
- [x] 테스트 사진의 PITR·S3 버전 복구 및 메타데이터·해시·복구 시간 기록 ([결과](results/recovery-drill-20261030.md))
- [x] 복구 사진의 브라우저 목록 표시·다운로드 재확인
- [x] A/B/C 전용 대상 자원 분리·적용·정상 경로 및 권한 차단 확인 ([인수인계](results/scenario-environments-20261030.md))
