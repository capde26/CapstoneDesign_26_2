# Backend

캡디 Spring Boot 백엔드 서버

## 개발 환경

- Java 21
- Spring Boot 4.1.1
- Gradle
- AWS S3
- AWS DynamoDB
- Amazon Cognito
- 기본 서버 포트: 8080

## 로컬 실행

Windows CMD 환경에서 `backend` 디렉터리로 이동한 뒤 필요한 환경변수를 설정한다.

```cmd
.\gradlew.bat bootRun
```

서버 실행 후 Health Check:

`http://localhost:8080/health`

정상 응답:

```json
{
  "status": "UP"
}
```

### 로컬 개발 포트

- Frontend: http://localhost:5500
- Backend: http://localhost:8080

프론트엔드와 백엔드는 서로 다른 포트를 사용한다.

프론트엔드 로컬 개발 주소(`http://localhost:5500`)에 대한 CORS 설정이 적용되어 있다.

## 환경변수

필요한 환경변수는 `.env.example`을 참고한다.

| 환경변수 | 용도 |
|---|---|
| `SERVER_PORT` | 백엔드 서버 포트 |
| `AWS_REGION` | AWS 리전 |
| `S3_BUCKET_NAME` | 사진 저장용 S3 버킷 |
| `DYNAMODB_FOLDERS_TABLE_NAME` | Folder DynamoDB 테이블 |
| `DYNAMODB_PHOTOS_TABLE_NAME` | Photo DynamoDB 테이블 |
| `COGNITO_ISSUER_URI` | Cognito JWT 발급자 URI |
| `COGNITO_CLIENT_ID` | Cognito App Client ID |

실제 AWS 자격증명과 비밀값은 저장소에 커밋하지 않는다.

배포 환경에서는 EC2 IAM Role의 임시 자격증명을 사용한다.


### 로컬 개발과 AWS 배포 환경변수

#### 로컬 개발

Windows CMD에서 백엔드를 실행할 경우 필요한 환경변수를 직접 설정한다.

```cmd
set "AWS_REGION=ap-northeast-2"
set "S3_BUCKET_NAME=버킷명"
set "DYNAMODB_FOLDERS_TABLE_NAME=폴더테이블명"
set "DYNAMODB_PHOTOS_TABLE_NAME=사진테이블명"
set "COGNITO_ISSUER_URI=Cognito 발급자 URI"
set "COGNITO_CLIENT_ID=Cognito App Client ID"

.\gradlew.bat bootRun
```

- `set` 명령어로 지정한 값은 현재 CMD 세션에서만 유지된다.
- CMD를 새로 실행하면 환경변수를 다시 설정해야 한다.
- `.env.example`은 필요한 환경변수를 안내하기 위한 예시 파일이며, 자동으로 환경변수를 설정하지는 않는다.
- AWS 자격증명, Access Token 등의 민감정보를 GitHub에 업로드하지 않는다.

#### AWS 배포

EC2 배포 환경에서는 인프라 설정을 통해 환경변수를 백엔드 프로세스에 전달할 수 있다.

- 환경변수는 EC2 실행 설정, Docker 또는 배포 스크립트 등을 통해 주입할 수 있다.
- EC2에서는 IAM Role을 이용해 AWS 임시 자격증명을 사용한다.
- 환경변수를 백엔드 코드에 직접 작성할 필요는 없다.
- CI/CD가 구축되면 코드 배포 및 서버 재시작도 자동화할 수 있다.

단, AWS 배포만으로 환경변수가 자동 설정되는 것은 아니다.
인프라 담당자가 환경변수 주입과 서버 실행 방식을 구성해야 한다.

배포 시 필요한 주요 환경변수:

- `AWS_REGION`
- `S3_BUCKET_NAME`
- `DYNAMODB_FOLDERS_TABLE_NAME`
- `DYNAMODB_PHOTOS_TABLE_NAME`
- `COGNITO_ISSUER_URI`
- `COGNITO_CLIENT_ID`
- `SERVER_PORT` (기본 포트 8080과 다르게 실행할 경우)


## Docker 실행

Docker Desktop 실행 후 `backend` 디렉터리에서 이미지를 빌드한다.

```bash
docker build -t capde-backend .
```

빌드한 이미지를 컨테이너로 실행한다.

```bash
docker run --name capde-backend-container -p 8080:8080 capde-backend
```

실제 AWS 연동에는 필요한 환경변수와 AWS 인증 설정이 별도로 제공되어야 한다.

서버 상태 확인:

`http://localhost:8080/health`

컨테이너 종료는 실행 중인 터미널에서 `Ctrl + C`를 입력한다.

실행 중인 컨테이너 확인:

```bash
docker ps
```

Docker 이미지 확인:

```bash
docker images
```

## Cognito JWT 인증

백엔드는 Cognito Access Token을 Bearer Token으로 전달받아 검증한다.

- `/health`는 인증 없이 접근 가능
- `/api/**`는 유효한 Access Token 필요
- JWT 서명 검증
- 발급자(`iss`) 검증
- App Client(`client_id`) 검증
- 만료시간(`exp`) 검증
- `token_use=access` 검증
- 검증된 JWT의 `sub`를 현재 사용자 ID로 사용

클라이언트가 요청에 포함한 `ownerId`, `userId` 등의 사용자 식별값은 인증 기준으로 신뢰하지 않는다.

### Cognito 사용자 이름 연동

백엔드는 Cognito `GetUser` API를 이용해 사용자 속성 `name`을 조회한다.

- 사용자의 Cognito `sub`를 폴더 및 사진 소유자 ID로 사용한다.
- Cognito `name`을 폴더의 `ownerName`, `folderName`에 사용한다.
- `name`이 없거나 비어 있으면 `sub`를 대체값으로 사용한다.
- 기존 폴더의 이름이 현재 Cognito 이름과 다르면 동기화한다.

## Folder metadata

사용자별 Folder 정보는 DynamoDB Folder 테이블에 저장한다.

- `folderId`: Cognito `sub`와 동일
- `ownerId`: 폴더 소유자의 Cognito `sub`
- `ownerName`: Cognito 사용자 이름
- `folderName`: Cognito 사용자 이름
- `createdAt`: 폴더 생성 시각

기본 키:

- PK: `folderId`
- Sort Key 없음

사용자는 하나의 개인 폴더를 가진다.

### 개인 폴더 자동 생성

로그인 후 프론트엔드에서 `GET /api/folders`를 호출하면 백엔드는 인증된 사용자의 폴더를 확인한다.

- 본인 폴더가 없으면 자동 생성한다.
- 이미 존재하면 기존 폴더를 유지한다.
- Cognito 사용자 이름이 변경되었으면 폴더 이름을 동기화한다.
- 폴더 ID와 소유자 ID는 계속 Cognito `sub`를 사용한다.

Cognito 로그인 자체에서 폴더를 생성하는 방식은 아니며, 로그인 후 폴더 목록 API 호출 시 생성된다.

## 폴더 목록 API

`GET /api/folders`

등록된 폴더 목록을 반환한다.

응답 예시:

```json
{
  "folders": [
    {
      "folderId": "user-123",
      "ownerId": "user-123",
      "ownerName": "홍길동",
      "folderName": "홍길동",
      "createdAt": "2026-10-09T00:00:00Z",
      "thumbnailUrl": "S3 Presigned GET URL"
    }
  ]
}
```

### 폴더 대표 이미지

각 폴더의 대표 이미지는 다음 조건으로 선정한다.

1. `status=READY`
2. `visibility=MEMBERS`
3. 위 조건을 만족하는 사진 중 가장 먼저 등록된 사진

등록 시각이 같다면 사진 ID를 기준으로 순서를 결정한다.

- `PRIVATE` 사진은 대표 이미지로 사용하지 않는다.
- 조건에 맞는 사진이 없다면 `thumbnailUrl`은 `null`이다.
- 대표 이미지 URL은 S3 Presigned GET URL이며 유효시간은 15분이다.
- 대표 이미지 URL은 DynamoDB에 저장하지 않고 조회 시 생성한다.

## Photo metadata

사진 메타데이터는 DynamoDB Photo 테이블에 저장한다.

- `photoId`: 사진 ID
- `ownerId`: 사진 소유자의 Cognito `sub`
- `uploaderId`: 실제 업로드한 사용자의 Cognito `sub`
- `folderId`: 사진이 속한 폴더 ID
- `objectKey`: S3 객체 키
- `visibility`: `PRIVATE` 또는 `MEMBERS`
- `status`: `PENDING` 또는 `READY`
- `contentType`: 파일 MIME 타입
- `size`: 파일 크기
- `createdAt`: 생성 시각
- `createdAtPhotoId`: GSI 정렬용 값

DynamoDB 구조:

- PK: `photoId`
- Sort Key 없음
- GSI: `byFolderCreatedAt`
  - Partition Key: `folderId`
  - Sort Key: `createdAtPhotoId`
  - Projection: `KEYS_ONLY`
- `createdAtPhotoId` 형식: `UTC-createdAt#photoId`

폴더 사진 조회 시 GSI에서 `photoId`를 가져온 뒤 Photo 원본 레코드를 다시 조회해 현재 상태와 권한을 확인한다.

### Photo status

사진 상태는 다음 두 값만 사용한다.

- `PENDING`: 파일 업로드 준비 후 S3 객체 검증이 완료되지 않은 상태
- `READY`: 업로드가 완료된 상태

일반 파일 업로드의 상태 전이:

`PENDING` → S3 객체 검증 성공 → `READY`

업로드 완료 검증에 실패하면 S3 객체와 Photo 레코드를 정리한다.

별도의 `FAILED`, `DELETING` 상태는 사용하지 않는다.

URL 업로드 방식은 S3 저장 성공 후 Photo 메타데이터를 `READY` 상태로 등록한다.

## 사진 업로드 준비 API

`POST /api/folders/{folderId}/photos/prepare`

로그인한 사용자가 자신의 폴더에 사진을 업로드하기 위한 Presigned PUT URL을 발급받는다.

요청 예시:

```json
{
  "visibility": "PRIVATE",
  "contentType": "image/png",
  "size": 1024
}
```

### 동작

- 인증된 Cognito `sub`와 `folderId`가 같아야 한다.
- 본인 폴더가 없으면 생성한다.
- JPG/JPEG(`image/jpeg`) 및 PNG(`image/png`)를 허용한다.
- 최대 파일 크기는 10MB이다.
- Photo 메타데이터를 `PENDING` 상태로 등록한다.
- S3 객체 키는 `{ownerId}/{photoId}` 형식을 사용한다.
- Presigned PUT URL 유효시간은 10분이다.
- Presigned URL 서명 조건에는 `Content-Type`을 포함하지 않는다.
- 완료 API에서 S3 객체의 Content-Type 및 크기를 검증한다.

응답 예시:

```json
{
  "photoId": "생성된 사진 ID",
  "uploadUrl": "S3 Presigned PUT URL"
}
```

## 사진 업로드 완료 API

`POST /api/photos/{photoId}/complete`

Presigned PUT URL로 S3 업로드를 완료한 뒤 백엔드에 검증을 요청한다.

### 검증 규칙

- 해당 사진의 소유자만 요청 가능
- Photo 상태가 `PENDING`이어야 함
- DynamoDB에 저장된 `objectKey`로 실제 S3 객체 조회
- S3 객체가 존재해야 함
- S3 객체의 Content-Type은 `image/jpeg` 또는 `image/png`여야 함
- 업로드 준비 시 저장된 Content-Type과 S3 Content-Type이 일치해야 함
- S3 객체 크기는 0보다 크고 10MB 이하여야 함
- 클라이언트가 제출했던 크기만 신뢰하지 않고 S3 객체 정보를 확인함

이 단계에서는 S3 객체 메타데이터를 기준으로 검증한다.

검증 성공 시 실제 Content-Type과 크기를 반영하고 상태를 `READY`로 변경한다.

성공 응답: `200 OK`

### 검증 실패

S3 객체가 없거나 검증에 실패하면 오류를 반환한다.

```json
{
  "code": "UPLOAD_NOT_COMPLETED",
  "message": "업로드가 완료되지 않았거나 파일 검증에 실패했습니다."
}
```

- 존재하는 잘못된 S3 객체와 Photo 레코드는 삭제한다.
- S3 객체가 없으면 `PENDING` Photo 레코드를 삭제한다.
- 별도의 `FAILED` 상태는 사용하지 않는다.

### 상태 코드

- `200`: 업로드 완료
- `400`: 업로드 검증 실패
- `401`: 인증 실패
- `403`: 소유자가 아닌 사용자
- `404`: 사진 없음
- `409`: 이미 `READY`이거나 상태 충돌
- `413`: 10MB 초과
- `500`: 서버 내부 오류

이미 `READY` 상태인 사진에 완료 요청을 다시 보내면 `409 Conflict`를 반환한다.

## 이미지 URL 업로드 API

`POST /api/folders/{folderId}/photos/url`

외부 이미지 URL을 입력해 본인 폴더에 사진을 등록한다.

요청 예시:

```json
{
  "imageUrl": "https://example.com/photo.png",
  "visibility": "MEMBERS"
}
```

성공 응답: `201 Created`

```json
{
  "photoId": "생성된 사진 ID"
}
```

### 처리 방식

1. Cognito JWT로 요청 사용자 확인
2. 본인 폴더 여부 확인
3. 외부 이미지 URL 검증 및 다운로드
4. 이미지 크기·형식 검증
5. S3에 객체 업로드
6. DynamoDB Photo 테이블에 `READY` 메타데이터 등록

기존 파일 업로드와 동일하게 S3 객체 키는 `{ownerId}/{photoId}`를 사용한다.

URL 업로드에는 별도 Presigned PUT URL 발급 및 업로드 완료 API 호출이 필요하지 않다.

### URL 및 이미지 검증

- HTTPS 주소만 허용
- URL 길이 최대 2048자
- 허용되지 않는 포트 및 URL 인증 정보 차단
- localhost, 사설 IP 및 일부 특수 목적 주소 차단
- DNS 조회 결과 검사 및 검증된 IP로 연결
- HTTP 리다이렉트 자동 추적 차단
- 외부 서버 응답 제한시간 적용
- HTTP 200 응답 확인
- JPG/JPEG, PNG만 허용
- Content-Type과 파일 헤더 확인
- 최대 파일 크기 10MB

외부 URL 접근에 대한 기본 보안 검사를 적용하지만, 이것만으로 모든 SSRF 공격이나 악성 파일 위험을 제거한다고 보장하지는 않는다.

S3 저장 후 DynamoDB 등록에 실패하면 업로드된 S3 객체 삭제를 시도한다.

## 폴더 사진 목록 API

`GET /api/folders/{folderId}/photos`

특정 폴더의 사진 목록을 조회한다.

### 조회 규칙

- `READY` 사진만 반환
- `PENDING` 사진 제외
- 소유자: `PRIVATE`, `MEMBERS` 모두 조회 가능
- 비소유자: `MEMBERS`만 조회 가능
- GSI `byFolderCreatedAt`으로 최신 사진부터 조회
- Photo 원본 레코드의 현재 상태와 공개 범위 재확인
- 생성 후 10분이 지난 `PENDING` 사진은 목록 조회 시 S3 객체 및 Photo 레코드 정리

응답 예시:

```json
{
  "photos": [
    {
      "photoId": "photo-123",
      "thumbnailUrl": "S3 Presigned GET URL",
      "visibility": "MEMBERS",
      "createdAt": "2026-10-09T00:00:00Z"
    }
  ]
}
```

### thumbnailUrl

- S3 비공개 객체에 접근하기 위한 Presigned GET URL
- 유효시간 15분
- DynamoDB에 저장하지 않음
- 다운로드 전용 URL과 구분하여 사용

현재 API에는 별도 페이지네이션이 구현되어 있지 않다.

DynamoDB Query의 페이지 처리도 추가되지 않았으므로 데이터가 많을 경우 전체 항목이 반환되지 않을 수 있다.

## 사진 상세 조회 API

`GET /api/photos/{photoId}`

### 접근 규칙

- `READY` 상태의 사진만 조회 가능
- 소유자는 `PRIVATE`, `MEMBERS` 모두 조회 가능
- 비소유자는 `MEMBERS`만 조회 가능
- 비소유자의 `PRIVATE` 사진 접근은 403 반환
- 사진이 없거나 `READY`가 아니면 404 반환
- S3 객체 키는 클라이언트 입력이 아닌 DynamoDB 메타데이터 사용

응답 예시:

```json
{
  "photoId": "photo-123",
  "imageUrl": "S3 Presigned GET URL",
  "folderId": "user-123",
  "visibility": "MEMBERS",
  "uploaderId": "user-123",
  "createdAt": "2026-10-09T00:00:00Z"
}
```

`imageUrl`은 상세 화면 표시용이며 유효시간은 15분이다.

## 사진 다운로드 URL 발급 API

`GET /api/photos/{photoId}/download-url`

사진 상세 조회와 동일한 접근 권한 검사를 적용한다.

- 소유자: `PRIVATE`, `MEMBERS` 다운로드 가능
- 비소유자: `MEMBERS` 다운로드 가능
- 비소유자의 `PRIVATE` 사진 다운로드 URL 요청은 403
- 존재하지 않거나 `READY`가 아닌 사진은 404
- Presigned GET URL 유효시간은 5분
- 다운로드 URL에 `Content-Disposition: attachment` 적용

### 다운로드 확장자

- JPEG: `{photoId}.jpg`
- PNG: `{photoId}.png`

응답 예시:

```json
{
  "photoId": "photo-123",
  "downloadUrl": "S3 Presigned GET URL"
}
```

`imageUrl`은 화면 표시용, `downloadUrl`은 파일 다운로드용으로 구분한다.

## 사진 공개 범위 변경

`PATCH /api/photos/{photoId}`

요청 예시:

```json
{
  "visibility": "PRIVATE"
}
```

또는:

```json
{
  "visibility": "MEMBERS"
}
```

동작:

- 사진 소유자만 변경 가능
- `READY` 상태의 사진만 변경 가능
- 같은 visibility로 요청해도 `200 OK`
- 사진 없음: 404
- 소유자가 아님: 403
- 상태 충돌: 409
- 잘못된 visibility 값: 400

## 사진 삭제

`DELETE /api/photos/{photoId}`

성공 응답:

```json
{
  "message": "사진이 삭제되었습니다."
}
```

동작:

- 사진 소유자만 삭제 가능
- S3 객체를 먼저 삭제한 뒤 DynamoDB Photo 메타데이터 삭제
- S3 삭제 실패 시 DynamoDB 데이터 유지
- S3 삭제 후 DynamoDB 삭제 실패 시 동일 DELETE 요청으로 재시도 가능
- 사진 없음: 404
- 소유자가 아님: 403

## 요청 ID 및 접근 판단 로그

각 HTTP 요청에 요청 ID를 부여하고 접근 권한 판단 결과를 로그에 기록한다.

### Request ID

- 요청 헤더: `X-Request-Id`
- 응답 헤더: `X-Request-Id`
- 허용 형식: 영문자, 숫자, `_`, `-`로 구성된 1~64자
- 유효하지 않거나 누락된 경우 서버에서 UUID 생성
- 요청 처리 동안 MDC에 저장하고 종료 시 정리

### 접근 판단 로그

로그에 다음 정보를 기록한다.

- `requestId`
- `requesterId`
- `photoId`
- `ownerId`
- `visibility`
- `decision`: `ALLOW` 또는 `DENY`
- `reason`: 접근 허용 또는 거부 사유

접근 판단 로그에 Access Token, Presigned URL, 이미지 원본 데이터를 기록하지 않는다.

인증 실패, 본인 및 타인 접근, `PRIVATE`/`MEMBERS` 접근 조건에 대한 회귀 테스트가 포함되어 있다.

## 공통 오류 응답

처리되지 않은 서버 오류는 다음 형식으로 응답한다.

```json
{
  "message": "서버 내부 오류가 발생했습니다."
}
```

기본 오류 응답은 `message`를 사용하며, 프론트엔드에서 오류를 구분해야 하는 일부 경우에만 `code`를 함께 반환한다.

## 테스트

`backend` 디렉터리에서 전체 테스트 실행:

```cmd
.\gradlew.bat clean test
```

특정 테스트 클래스만 실행:

```cmd
.\gradlew.bat test --tests "com.capde.backend.photo.PhotoUploadFromUrlServiceTest"
```

주요 테스트 범위:

- Cognito 사용자 이름 연동
- 폴더 자동 생성 및 이름 동기화
- JPEG·PNG 업로드 준비 및 완료
- URL 사진 업로드와 실패 시 정리
- 기본적인 위험 URL 차단
- 폴더 대표 이미지 선정
- 사진 목록·상세·다운로드
- 사진 공개 범위 수정 및 삭제
- 접근 권한 회귀 테스트
- 요청 ID 및 접근 판단 로그

## 현재 구현 범위 및 유의사항

- 애플리케이션 수준의 폴더당 사진 개수 제한은 적용하지 않는다.
- 사진 목록 및 폴더 목록에 페이지네이션이 구현되어 있지 않다.
- Presigned URL은 유효시간이 지나면 다시 발급받아야 한다.
- Cognito 계정 삭제 시 DynamoDB 폴더·사진 정보와 S3 객체가 자동 삭제되지는 않는다.
- URL 이미지 업로드에는 기본적인 네트워크 및 이미지 검사가 적용되어 있지만, 배포 환경에서는 추가적인 보안 검토가 필요하다.
