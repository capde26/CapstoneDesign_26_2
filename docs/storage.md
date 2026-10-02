 # S3 및 DynamoDB 구성

## 애플리케이션 연결 정보

AWS_REGION=ap-northeast-2
S3_BUCKET_NAME=capstone-gallery-dev-photos-967307910041-ap-northeast-2
DYNAMODB_FOLDERS_TABLE_NAME=capstone-gallery-dev-folders
DYNAMODB_PHOTOS_TABLE_NAME=capstone-gallery-dev-photos

감사 로그 버킷: capstone-gallery-dev-audit-logs-967307910041-ap-northeast-2

사진 버킷과 감사 로그 버킷은 Terraform 상태 저장 버킷과 분리한다.
AWS 자격증명은 코드나 환경변수 예시 파일에 기록하지 않는다.

## S3 설정

두 버킷 공통:

- 퍼블릭 액세스 차단 4개 항목 활성화
- BucketOwnerEnforced로 ACL 비활성화
- 기본 암호화 SSE-S3
- 버전 관리 활성화
- 일반 클라이언트의 HTTP 요청 거부
- force_destroy=false

사진 버킷 CORS:

- Origin: http://localhost:5500
- Methods: GET, HEAD, PUT
- Allowed headers: *
- Exposed headers: ETag

프론트 배포 주소가 정해지면 Terraform의 s3_allowed_origins에 추가한다.
현재 업로드 방식은 Presigned PUT을 기준으로 한다.

## 사진 파일 저장 규칙

Object Key:

{ownerId}/{photoId}

- ownerId: 검증된 Cognito 토큰의 sub
- photoId: 백엔드에서 생성한 UUID
- 전체 Object Key는 백엔드에서 생성
- MEMBERS 공개 사진도 S3에서는 비공개로 유지
- 백엔드가 권한 확인 후 Presigned URL 발급
- 토큰과 전체 Presigned URL은 로그에 남기지 않음

## DynamoDB 규격

   테이블      파티션 키             정렬 키
  ━━━━━━━━━  ━━━━━━━━━━━━━━━━━━  ━━━━━━━━━
   folders    folderId: String    없음
  ─────────  ──────────────────  ─────────
   photos     photoId: String     없음

사진 테이블 GSI:

- 이름: byFolderCreatedAt
- 파티션 키: folderId — String
- 정렬 키: createdAtPhotoId — String
- Projection: KEYS_ONLY
- createdAtPhotoId 형식: UTC 생성 시각#photoId

예시:

2026-10-02T00:00:00.000Z#photo-001

두 테이블은 온디맨드 용량 모드와 삭제 방지를 사용한다.

## 조회 및 권한 검사

1. GSI에서 폴더별 사진 ID 조회
2. 원본 사진 테이블을 강한 일관성으로 읽기
3. 최신 status와 소유자·공개 범위 확인
4. 허용된 사진만 응답

- 본인 사진: ownerId가 토큰의 sub와 일치하고 status=READY
- 다른 사용자 사진: status=READY이고 visibility=MEMBERS
- GSI에는 반영 지연이 있을 수 있음
- BatchGetItem 사용 시 결과 순서 복원과 UnprocessedKeys 재시도 필요
- 권한 검사 후 결과가 적어도 다음 페이지가 존재할 수 있음

## 실험 데이터 정리 정책

- 수동 S3 검증 파일은 _infra-check/ 아래에 저장한다.
- 수동 DB 검증 항목은 infra-check- 접두사로 식별한다.
- 실제 서비스 데이터에 위 테스트 식별자를 사용하지 않는다.
- 테스트가 끝나면 생성한 Object Key와 DB 기본 키를 확인해 개별 삭제한다.
- S3 테스트 파일은 이전 버전과 삭제 마커까지 확인해 정리한다.
- 사진 테이블의 항목 삭제 후 GSI 반영 여부도 확인한다.
- 전체 버킷 비우기·전체 테이블 삭제로 테스트 데이터를 정리하지 않는다.
- Terraform 상태 버킷은 실험 데이터 정리 대상에서 제외한다.

현재 자동 만료 Lifecycle과 DynamoDB TTL은 설정하지 않았다.
일반 사진, 이전 버전, 감사 로그는 자동 삭제되지 않는다.
보관 중인 이전 버전에도 저장 비용이 발생하므로 정기적으로 사용량을 확인한다.

서비스 사진의 삭제·보관 정책은 백엔드 담당자와 별도 합의한다.
감사 로그의 보관 기간과 실제 수집 연결은 이슈 #27에서 확정한다.

## 검증 결과

작업자가 콘솔에서 확인한 결과:

- [x] Terraform 적용 후 No changes
- [x] S3 공개 접근 차단·ACL·암호화·버전 관리·정책 확인
- [x] 사진 버킷 CORS 설정 확인
- [x] 관리자 테스트 파일 업로드·다운로드 성공
- [x] 서명 없는 객체 URL의 익명 접근 차단 확인
- [x] 폴더·사진 테이블 기본 키 및 GSI 설정 확인
- [x] 테스트 항목 저장 및 기본 키 조회 성공
- [x] GSI 조회 시 키 3개만 반환되는 것 확인
- [x] 테스트 파일 버전 및 DB 항목 정리 완료

후속 통합 검증:

- [ ] 백엔드 실행 역할로 S3·DynamoDB 접근
- [ ] 실제 프론트 Origin에서 Presigned 업로드·다운로드
- [ ] 서비스 API의 소유자·공개 범위 검사
- [ ] 감사 로그 수집 연결