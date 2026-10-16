# 로그 수집 및 운영 (#27)

## 구분해야 하는 세 가지 기록

| 기록 | 저장소 | 의미 | 보관 |
| --- | --- | --- | --- |
| HTTP API 접근 | `/capstone/dev/api-access` | API Gateway에 도착한 요청의 ID, 라우트, 상태 코드 | 30일 |
| 앱 stdout/stderr | `/capstone/dev/backend` | 애플리케이션 기동·오류 및 Presigned URL 발급 | 30일 |
| CloudTrail | 기존 `capstone-gallery-dev-audit-logs-967307910041-ap-northeast-2` 버킷의 `cloudtrail/` | 관리 작업 및 사진 버킷 객체에 대한 실제 S3 API 요청 | 현재 버전 생성 후 90일 만료, 비현재 버전 전환 후 90일 삭제 |

URL 발급은 백엔드에서 수행하는 로컬 서명 작업이며 S3 접근 성공을 의미하지 않는다.
CloudTrail의 GetObject/PutObject 등도 실패 이벤트일 수 있으므로 errorCode를 함께 확인한다.
다운로드 완료(사용자 디스크 저장) 여부는 S3 API 성공만으로 판정하지 않는다.
버전 관리로 인해 감사 객체의 실제 제거는 정상적인 만료 흐름에서 약 180일 뒤일 수 있고,
S3 Lifecycle은 비동기로 동작한다. CloudWatch 만료 삭제도 즉시 완료를 보장하지 않는다.

## 구성

`observability.tf`가 두 CloudWatch 로그 그룹, 앱 역할의 쓰기 정책, 감사 버킷 Lifecycle,
관리·사진 객체 이벤트용 multi-region Trail 및 감사 읽기 전용 정책을 관리한다.
기존 감사 버킷을 재사용하며 public access block, SSE-S3, BucketOwnerEnforced,
버전 관리, TLS 강제를 유지한다. CloudTrail 쓰기는 해당 Trail의 SourceArn과 계정 경로로 제한한다.
Trail은 로그 파일 무결성 검증(digest)을 사용한다. Object Lock/WORM을 구성한 것은 아니다.
사진 버킷 외의 S3 객체 데이터 이벤트와 CloudTrail Lake/Insights는 수집하지 않는다.
다른 Trail의 셀렉터는 변경하지 않는다. 최초 적용 전 기존 Trail을 조회하여 중복 관리/데이터 이벤트 과금을 확인한다.

EC2 Docker awslogs driver가 instance role로 CreateLogStream/PutLogEvents만 호출한다.
앱 역할에는 감사 버킷 읽기·삭제 권한을 부여하지 않는다.
감사 담당자는 `terraform output -json observability`의 audit_read_policy를 관리자가 지정한 IAM 사용자/역할에 연결해 조회한다.
정책은 별도 생성만 하며 임의 사용자에게 자동 연결하지 않는다. 기존 계정 관리자의 접근은 별도 IAM 정책에 따른다.

## 적용 순서와 롤백

작업자 추가 권한 정의는 `infra/iam/issue27-operator-policy.json`에 있다.
2026-10-16 사용자 승인 후 관리형 정책 `CapstoneIssue27Observability`를 생성해 `tthungjun`에 연결했다.
사용자 인라인 정책은 기존 정책을 포함한 용량 제한으로 연결할 수 없어 관리형 정책을 사용했다.
프로젝트 Trail/두 로그 그룹으로 제한하며, API Gateway 로그 전달 API의 리소스 정책 관리 권한은 서울 리전의 `Resource: *`가 필요하다.
이는 로그 조회 전용 정책과 다르며 계정의 로그 전달 정책을 변경할 수 있으므로 적용 작업 후 관리자와 회수 여부를 결정한다.
이 파일은 자동 연결되지 않는다. 기존 S3/IAM/API Gateway Terraform 권한에 더하는 정책이며 삭제 권한까지 포함한 전체 운영 정책은 아니다.

1. 현재 develop 자동 배포는 로그 그룹이 없는 상태에서 새 awslogs 컨테이너를 시작할 수 없다.
2. 이 PR은 **Terraform 적용 후에** 병합한다. 원격 상태/변수는 기존 설정을 사용한다.
3. `terraform plan -out=issue27.tfplan`을 검토한다. 기존 EC2 교체·사진 삭제는 없어야 한다.
4. `terraform apply issue27.tfplan`로 로그 그룹/역할/Trail/API 스테이지 설정을 적용한다.
5. Trail 상태와 이벤트 선택 범위를 확인하고, PR 병합으로 백엔드를 자동 배포한다.
6. 새 컨테이너가 awslogs를 사용하는지, CloudWatch 기동 로그가 보이는지 확인한다.

로그 그룹을 자동 생성하지 않으며 잘못된 IAM/그룹 설정으로 시작이 실패하면 기존 컨테이너로 복구한다.
배포 스크립트가 보관한 기존 컨테이너는 원래 로깅 설정을 그대로 유지한다.
awslogs 전송은 non-blocking 4MiB 버퍼를 사용한다. 장애/과부하 때 로그가 유실될 수 있으며 무손실 감사 원장으로 간주하지 않는다.
CloudTrail 전달 지연도 있으므로 바로 기록이 없다는 이유만으로 접근이 없었다고 단정하지 않는다.

## 민감정보 정책

- API 접근 로그는 requestId, requestTime, httpMethod, routeKey, status, responseLength만 허용한다.
- 실제 URL path/query, 요청/응답 본문, Authorization/Cookie, JWT claim, integration error 원문은 기록하지 않는다.
- 앱 URL 발급 로그는 `event=presigned_url_issued`, purpose, method, objectKeyHash(SHA-256), expiresSeconds만 기록한다.
- purpose는 UPLOAD/DETAIL/DOWNLOAD/THUMBNAIL 중 하나다. 해시는 상관관계용이며 익명성 보장은 아니다.
- 성공적으로 서명한 뒤에만 기록한다. URL 자체, Cognito sub 원문, 이름, 이메일, 토큰은 기록하지 않는다.
- 처리되지 않은 예외는 클래스명만 남기고 메시지/Throwable 원문은 남기지 않는다. 이로 인해 상세 장애 분석에는 추가 재현이 필요하다.
- 운영에서 HTTP wire/request-body DEBUG 로깅을 켜지 않는다. 새로운 라이브러리 로그도 검토한다.
- CloudTrail 원본은 제한된 감사 저장소에 보관한다. 원본의 userIdentity/IP/requestParameters는 민감할 수 있으므로 공유하지 않는다.
- SSM 명령에 비밀값을 직접 넣지 않는다. CloudTrail 관리 이벤트에 요청 파라미터가 기록될 수 있다.
- 검증 시 토큰·전체 Presigned URL을 셸 인자, history, 채팅, CI 출력에 붙이지 않는다.

## 조회와 검증

Terraform 출력값을 확인한다.

```bash
terraform output -json observability
aws cloudtrail get-trail-status --name capstone-gallery-dev-audit --region ap-northeast-2
aws cloudtrail get-event-selectors --trail-name arn:aws:cloudtrail:ap-northeast-2:967307910041:trail/capstone-gallery-dev-audit --region ap-northeast-2
aws logs tail /capstone/dev/backend --since 10m --region ap-northeast-2
```

API Gateway의 `/health` 및 무토큰 `/api/folders`를 호출해 접근 로그의 상태 200/401을 확인한다.
로그 Insights에서 API 그룹을 선택해 다음을 실행한다.

```text
fields @timestamp, requestId, routeKey, status
| sort @timestamp desc
| limit 50
```

실제 계정으로 프론트에 로그인하고 테스트 JPG 업로드 준비·PUT·완료·상세·다운로드를 수행한다.
앱 그룹에서 발급 이벤트를 확인한다.

```text
fields @timestamp, @message
| filter @message like /event=presigned_url_issued/
| parse @message /purpose=(?<purpose>\w+) method=(?<method>\w+) objectKeyHash=(?<keyHash>[a-f0-9]+) expiresSeconds=(?<ttl>\d+)/
| display @timestamp, purpose, method, keyHash, ttl
| sort @timestamp desc
```

CloudTrail Event history/lookup-events는 관리 이벤트 조회용이며 S3 데이터 이벤트 확인에 사용하지 않는다.
전달된 감사 객체의 날짜 범위를 선택해 로컬의 접근 제한된 폴더로 내려받는다(예: 작업자의 날짜로 교체).

```bash
umask 077
mkdir -p /private/tmp/capstone-audit-review
aws s3 cp s3://capstone-gallery-dev-audit-logs-967307910041-ap-northeast-2/cloudtrail/AWSLogs/967307910041/CloudTrail/ap-northeast-2/2026/10/16/ /private/tmp/capstone-audit-review/ --recursive --exclude '*' --include '*.json.gz'
python3 tools/audit/summarize_cloudtrail.py /private/tmp/capstone-audit-review/*.json.gz
```

요약기는 allowlist 필드와 requestParameters.key의 SHA-256만 출력한다.
기본 앱 키(sub/UUID)는 특별한 URL 인코딩이 없으므로 앱 해시와 대응한다. 향후 임의 파일명을 키에 넣으면 인코딩 정규화 정책을 함께 검토한다.
발급 시각·용도·keyHash와 S3 eventTime/eventName/keyHash를 비교한다. 둘은 일대일 매핑이 아니다.
URL 하나로 여러 번 접근하거나 발급 후 접근하지 않을 수 있고, 서명 주체는 EC2 역할이므로 CloudTrail 사용자 ARN만으로 최종 사용자를 구별할 수 없다.
요약 후 원본은 보관 정책에 따라 로컬에서 제거한다. 원본을 Git에 커밋하지 않는다.

실데이터 민감정보 점검은 조회 권한을 가진 담당자가 로그 본문을 외부 출력하지 않고
`Authorization`, `Bearer`, `X-Amz-Signature`, `X-Amz-Security-Token` 등의 포함 여부를 집계하고,
모든 URL에 대한 로그 호출 및 새 라이브러리 로그를 검토한다. 단순 패턴 검사만으로 모든 비밀정보 부재를 증명할 수는 없다.

## 비용 확인

- CloudTrail 관리 이벤트 첫 사본은 무료이나 중복 Trail 사본은 과금될 수 있다.
- S3 데이터 이벤트는 사진 버킷에만 한정한다. 표준 Trail 요금 기준 10만 이벤트당 USD 0.10이며 100만 이벤트는 USD 1.00이다.
- 위 금액은 데이터 이벤트 요금만이다. 감사 S3 저장/요청, CloudWatch 수집·저장·Insights 조회, 기존 NAT 비용은 별도다.
- CloudWatch 실제 단가는 서울 리전·로그 종류별 요금을 적용한다. 입력량/저장량을 보지 않고 총액을 고정 추정하지 않는다.
- 비용 확인일: 2026-10-16. [CloudTrail 가격](https://aws.amazon.com/cloudtrail/pricing/), [CloudWatch 가격](https://aws.amazon.com/cloudwatch/pricing/).
- CloudWatch IncomingBytes/StoredBytes와 S3 버킷 용량을 확인하고, Cost Explorer에서 CloudTrail/CloudWatch/S3 및 usage type별 일별 비용을 비교한다. 청구 데이터는 지연된다.
- API health 요청도 로그량을 늘린다. 확인 쿼리는 기간을 좁히고 무제한 tail을 장기 실행하지 않는다.

```bash
aws ce get-cost-and-usage --region us-east-1 --time-period Start=2026-10-01,End=2026-10-17 --granularity DAILY --metrics UnblendedCost --group-by Type=DIMENSION,Key=SERVICE
```

## 환경 정리 절차

운영 환경의 삭제를 검증 목적으로 실행하지 않는다. 먼저 `terraform plan -destroy`로 목록만 검토하고 계획 파일을 보관한다.

1. GitHub의 Backend Deploy/Backend Rollback Verification 워크플로를 중지하고 실행 중인 SSM 명령이 없는지 확인한다.
2. 마지막 감사 자료·상태 파일·복구용 이미지의 보존 요건을 확인한다. Trail의 무결성 검증과 조회 증거를 먼저 보관한다.
3. API 접근 로그를 끄고 앱 컨테이너를 중지한 뒤 로그가 더 이상 들어오지 않는지 확인한다.
4. 새 사진 데이터 이벤트를 중지하려면 셀렉터 전체를 읽고 ManagementEvents는 유지한 채 데이터 셀렉터만 Terraform에서 제거한다.
5. 전체 해체라면 EC2·ALB·API·NAT·엔드포인트 등 마지막 관리 작업까지 감사 기록이 전달됐는지 확인한 후 Trail을 중지/제거한다.
6. 로그 그룹과 버킷은 보존 기한이 끝나기 전 삭제하지 않는다. 남겨야 하는 감사 리소스는 별도 Terraform 상태로 계획적으로 이관한 뒤 서비스 상태만 해체한다.
7. 감사 버킷이 비어 있지 않으면 force_destroy=false가 삭제를 차단한다. 버전 관리 버킷에서는 현재 객체뿐 아니라 비현재 버전과 삭제 마커도 별도로 확인해야 한다.
8. 보존 의무 종료와 삭제 승인이 확인된 경우에만 버전/마커를 제거하고 최종 Terraform destroy를 수행한다. `aws s3 rm --recursive`만으로 버전 관리 버킷이 비워지지 않는다.
9. 계정의 다른 서비스를 위한 공용 GitHub OIDC provider/기존 Trail/상태 버킷을 실수로 제거하지 않도록 최종 계획을 확인한다.
10. Cost Explorer와 EC2/EIP/NAT/ALB/ECR/S3/Logs 목록으로 잔존 리소스와 비용을 재확인한다. 기록 삭제는 청구 항목이 즉시 사라진다는 의미가 아니다.

본 PR은 정리 절차만 문서화하며 실제 사용자 사진·감사 로그·운영 리소스를 삭제하지 않는다.

## 검증 기록

2026-10-16 구현 검증:

- `bash ./gradlew test bootJar --no-daemon`: 99 tests, 실패/건너뜀 0, JAR 빌드 성공.
- `python3 -m unittest discover -s tools/audit -p 'test_*.py'`: 3 tests 성공.
- `terraform fmt -check`, `terraform validate`, 배포/롤백 스크립트 `bash -n`, `git diff --check`: 성공.
- 기존 원격 상태 기준 Terraform plan: **6 add, 2 change, 0 destroy**. 기존 감사 버킷 정책과 API 스테이지만 수정하며 EC2 교체 없음.
- 최초 CloudTrail/Logs 권한 부족은 사용자 승인 후 관리형 정책 연결로 해결했다. 기존 Trail 목록은 비어 있어 중복 Trail은 없었다.
- GitHub PR CI: Backend Deploy의 test와 Audit Tools Test 성공, PR이므로 실제 deploy는 건너뜀.
- 환경 삭제는 실행하지 않았다. 2026-10-01~15일 Cost Explorer 조회를 시도했지만 `ce:GetCostAndUsage` AccessDenied로 실제 청구 금액은 확인하지 못했다. 청구 조회 권한은 로그 배포 정책에 포함하지 않았으며 비용은 요금 기준/확인 절차를 기록했다.

2026-10-16 실제 적용 검증:

- [PR #65](https://github.com/capde26/CapstoneDesign_26_2/pull/65) 병합 전 Terraform apply: **6 added, 2 changed, 0 destroyed**. 적용 후 plan: **No changes**.
- [배포 실행](https://github.com/capde26/CapstoneDesign_26_2/actions/runs/38861208215): 테스트·ECR push·SSM 배포·health 모두 성공.
- 배포 이미지: `sha-f642e74b8cdd0dcb0fa0404302c8364dfe00a97e-38861208215-1`.
- 두 CloudWatch 그룹 retention 30일, 앱 그룹에 새 이미지의 스트림과 `Started BackendApplication` 확인.
- API 접근 로그: 2026-10-16 06:24:54 UTC `GET /health` 200, 무토큰 `ANY /{proxy+}` 401 확인. 허용한 6개 필드만 기록됨.
- CloudTrail IsLogging=true, ManagementEvents 및 사진 버킷 객체 한정 셀렉터 확인. 감사 S3에 관리 이벤트 파일 전달, LatestDeliveryError 없음 확인.
- 수집한 앱 기동 로그 18건에서 Authorization/Bearer/서명 URL/보안 토큰/secret key 패턴 0건. 이는 해당 표본 검사 결과이며 모든 향후 로그의 부재를 보장하지 않는다.
- `terraform plan -destroy`를 실행해 정리 계획 생성 성공. `-out` 없이 검토만 했으며 실제 삭제는 하지 않았다. 감사 버킷 보존/버전 삭제 승인 등 위 절차가 선행되어야 한다.
- 로그인 사용자 테스트 후 아래 실제 데이터 이벤트 대조까지 완료했다.

### 로그인 사용자 사진 테스트 대조

2026-10-16 사용자가 테스트 JPG 업로드·상세 보기·다운로드를 완료한 후 확인했다.
테스트 객체의 SHA-256 해시 `46a97412c49b9292b5c4cc1d0836eec6c1f47d9efc5d03017cf274abe322d817`가 앱과 CloudTrail에서 일치했다.

| 기록 | 시각(UTC) | 확인 결과 |
| --- | --- | --- |
| 앱 UPLOAD URL 발급 | 06:40:08 | PUT, 유효시간 600초 |
| 앱 DETAIL URL 발급 | 06:40:14 | GET, 유효시간 900초 |
| 앱 DOWNLOAD URL 발급 | 06:40:24 | GET, 유효시간 300초 |
| CloudTrail PutObject | 06:40:10 | errorCode 없음 |
| CloudTrail HeadObject | 06:40:10 | errorCode 없음 |
| CloudTrail GetObject | 06:40:13, 06:40:18, 06:40:25 | 모두 errorCode 없음 |

PutObject eventID는 `fbb7b7b1-c0b1-47ad-832c-c94b631aab02`, 마지막 GetObject eventID는
`d1d9f432-3ac8-4b83-93a1-a4478f21e02a`이다. 원본 URL·토큰·사용자 이름·원본 객체 키는 문서에 기록하지 않았다.
앱 발급과 S3 API 접근은 별도 기록이며 같은 객체 해시와 시간대로 대조했다. 각 GET이 어느 발급 URL을 사용했는지까지 일대일로 증명하는 것은 아니다.
사용자가 다운로드 성공을 확인했으며 S3 이벤트 자체로 로컬 파일 저장 완료를 판정하지 않는다.

테스트 이후 앱 로그 26건(발급 로그 8건 포함)을 점검했고 Authorization/Bearer/X-Amz-Signature/
X-Amz-Security-Token/AWS_SECRET_ACCESS_KEY 패턴은 각각 0건이었다. 발급 로그는 허용한 필드만 기록됐다.
CloudTrail 원본은 감사 저장소에 제한해 보관하고 공유 시 요약 도구를 사용한다.
