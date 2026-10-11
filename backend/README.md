# Backend

캡디 Spring Boot 백엔드 서버

## 개발 환경

- Java 21
- Spring Boot 4.1.1
- Gradle
- 기본 서버 포트: 8080

## 로컬 실행

Windows 환경에서 프로젝트 루트에서 다음 명령어를 실행

```bash
.\gradlew.bat bootRun

서버 실행 후 Health Check:
http://localhost:8080/health

정상 응답:
{
  "status": "UP"
}

## 로컬 개발 포트

- Frontend: http://localhost:5500
- Backend: http://localhost:8080

프론트엔드와 백엔드는 서로 다른 포트를 사용
프론트엔드 로컬 개발 주소(http://localhost:5500)에 대한 CORS 설정이 적용되어 있음

## 환경변수

필요한 환경변수는 .env.example 참고
- SERVER_PORT
- AWS_REGION
- S3_BUCKET_NAME
- DYNAMODB_FOLDERS_TABLE_NAME
- DYNAMODB_PHOTOS_TABLE_NAME
- COGNITO_ISSUER_URI
- COGNITO_CLIENT_ID


## 공통 오류 응답

백엔드에서 처리되지 않은 오류가 발생하면 다음 형식으로 응답:

{
  "message": "서버 내부 오류가 발생했습니다."
}

기본 오류 응답은 message만 사용하며,
프론트 동작 구분이 필요한 일부 오류에서만 code를 함께 사용한다.

## Docker 실행

Docker Desktop을 실행한 상태에서 프로젝트 루트에서 이미지 빌드

```bash
docker build -t capde-backend .
```

빌드한 이미지를 컨테이너로 실행

```bash
docker run --name capde-backend-container -p 8080:8080 capde-backend
```

실행 후 다음 주소에서 서버 상태를 확인할 수 있음

```text
http://localhost:8080/health
```

정상 응답:

```json
{
  "status": "UP"
}
```

컨테이너 실행을 종료하려면 실행 중인 터미널에서 `Ctrl + C` 입력

실행 중인 컨테이너 확인:

```bash
docker ps
```

Docker 이미지 확인:

```bash
docker images
```


## Photo metadata

사진 메타데이터는 DynamoDB Photo 테이블에 저장한다.

- `photoId`: 사진 ID
- `ownerId`: 사진 소유자의 Cognito sub
- `uploaderId`: 실제 사진을 업로드한 사용자의 Cognito sub
- `folderId`: 사진이 속한 폴더 ID
- `objectKey`: S3 객체 키
- `visibility`: `PRIVATE` 또는 `MEMBERS`
- `status`: `PENDING` 또는 `READY`
- `contentType`: 파일 MIME 타입
- `size`: 파일 크기
- `createdAt`: 생성 시각
- `createdAtPhotoId`: GSI 정렬용 값

- PK: `photoId`
- GSI: `byFolderCreatedAt`
  - Partition Key: `folderId`
  - Sort Key: `createdAtPhotoId`
  - Projection: `KEYS_ONLY`
- `createdAtPhotoId` 형식: `UTC-createdAt#photoId`
- 폴더 사진 조회 시 GSI에서 `photoId`를 조회한 뒤, Photo 원본 레코드를 다시 읽어 현재 상태와 권한을 확인한다.

### Photo status

사진 상태는 다음 두 값만 사용한다.

- `PENDING`: 업로드 준비 후 S3 객체 검증이 완료되지 않은 상태
- `READY`: S3 객체 검증이 완료된 상태

정상적인 상태 전이는 다음과 같다.

`PENDING` → S3 객체 검증 성공 → `READY`

S3 객체 검증에 실패한 경우 `FAILED` 상태를 추가하지 않고,
업로드된 S3 객체와 `PENDING` Photo 레코드를 삭제한다.

`FAILED`, `DELETING` 등의 추가 상태는 사용하지 않는다.
폴더 사진 목록 조회 시 `READY` 사진만 반환한다.
`PENDING` 사진은 응답에서 제외하며, 생성 후 10분이 지난 `PENDING`은 해당 조회 시점에 정리한다.

## AWS environment variables

백엔드에서 사용하는 AWS 관련 환경변수는 다음과 같다.

| 환경변수 | 용도 |
| --- | --- |
| `AWS_REGION` | AWS 리전 |
| `S3_BUCKET_NAME` | 사진을 저장하는 S3 버킷 이름 |
| `DYNAMODB_FOLDERS_TABLE_NAME` | Folder DynamoDB 테이블 이름 |
| `DYNAMODB_PHOTOS_TABLE_NAME` | Photo DynamoDB 테이블 이름 |

실제 AWS 자격증명이나 비밀값은 저장소에 커밋하지 않는다.
배포 환경에서는 EC2 IAM Role의 임시 자격증명을 사용한다.

## Cognito JWT 인증

백엔드는 Cognito에서 발급한 Access Token을 Bearer Token으로 전달받아 검증한다.

- `/health`는 인증 없이 접근 가능
- `/api/**`는 유효한 Access Token이 필요
- JWT 서명 검증
- 발급자(`iss`) 검증
- App Client(`client_id`) 검증
- 만료시간(`exp`) 검증
- `token_use=access` 검증
- 검증된 JWT의 `sub`를 현재 사용자 ID로 사용

클라이언트가 요청에 포함한 `ownerId`, `userId` 등의 사용자 식별값은 인증 기준으로 신뢰하지 않는다.

### Cognito 환경변수

| 환경변수 | 용도 |
| --- | --- |
| `COGNITO_ISSUER_URI` | Cognito User Pool의 JWT 발급자 URI |
| `COGNITO_CLIENT_ID` | Cognito App Client ID |

실제 Cognito 설정값은 저장소에 직접 작성하지 않고 배포 환경에서 환경변수로 주입한다.

## Folder metadata

사용자별 Folder 정보는 DynamoDB Folder 테이블에 저장한다.

- `folderId`: 사용자 폴더 ID이며 Cognito `sub`와 동일
- `ownerId`: 폴더 소유자의 Cognito `sub`
- `ownerName`: 현재는 Cognito `sub` 값을 저장
- `folderName`: 현재는 최초 생성 시 Cognito `sub` 값을 저장하며 별도 이름 변경 기능은 사용하지 않는다.
- `createdAt`: 폴더 생성 시각

- PK: `folderId`
- 사용자는 하나의 Folder만 가진다.
- 사용자의 Folder가 없는 상태에서 Folder가 필요한 API가 호출되면 자동으로 생성한다.

## 사진 업로드 준비 API

로그인한 사용자가 자신의 Folder에 사진을 업로드하기 위한 Presigned PUT URL을 발급한다.

### 요청

`POST /api/folders/{folderId}/photos/prepare`

요청 예시:

```json
{
  "visibility": "PRIVATE",
  "contentType": "image/jpeg",
  "size": 1024
}
```

### 동작

- 인증된 사용자의 Cognito `sub`와 `folderId`가 동일해야 한다.
- Folder가 없으면 자동으로 생성한다.
- JPG/JPEG(`image/jpeg`)만 허용한다.
- 최대 파일 크기는 10MB이다.
- Photo 메타데이터를 `PENDING` 상태로 저장한다.
- S3 객체 키는 `{ownerId}/{photoId}` 형식을 사용한다.
- Presigned PUT URL의 유효시간은 10분이다.
- Presigned URL 서명 조건에는 `Content-Type`을 포함하지 않는다.
- 업로드 완료 후 별도 완료 API에서 실제 S3 객체의 파일 형식과 크기를 다시 검증한다.

### 응답

```json
{
  "photoId": "생성된 사진 ID",
  "uploadUrl": "S3 Presigned PUT URL"
}
```

## 폴더 사진 목록 API

로그인한 사용자가 특정 Folder의 사진 목록을 조회한다.

### 요청

`GET /api/folders/{folderId}/photos`

페이지네이션은 사용하지 않으며 폴더 내 사진 목록 전체를 반환한다.

### 조회 규칙

- `READY` 상태 사진만 응답에 포함한다.
- `PENDING` 상태 사진은 응답에 포함하지 않는다.
- Folder 소유자가 조회하면 `PRIVATE`, `MEMBERS` 사진을 모두 반환한다.
- Folder 비소유자가 조회하면 `visibility=MEMBERS`인 사진만 반환한다.
- GSI `byFolderCreatedAt`을 사용해 최신 사진부터 조회한다.
- GSI에서 조회한 `photoId`로 Photo 원본 레코드를 다시 조회해 현재 상태와 공개 범위를 확인한다.
- 생성 후 10분이 지난 `PENDING` 사진은 목록 조회 시 S3 객체와 DynamoDB Photo 레코드를 정리한다.

### 응답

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

`thumbnailUrl`은 Private S3 객체를 화면에 표시하기 위한 Presigned GET URL이다.
- 유효시간은 15분이다.
- DynamoDB에는 저장하지 않는다.
- 폴더 목록 API를 호출할 때마다 새로 생성한다.
- 다운로드용 Presigned URL과는 별도로 사용한다.
페이지네이션 없이 전체 목록을 스크롤 방식으로 표시하므로, 오래 열린 화면에서 아직 로드되지 않은 썸네일의 URL이 만료될 수 있다.


## 사진 상세 조회 API

로그인한 사용자가 특정 사진의 상세 정보를 조회한다.

### 요청
`GET /api/photos/{photoId}`

### 접근 규칙
- 사진이 존재해야 한다.
- `READY` 상태 사진만 조회할 수 있다.
- 사진 소유자는 `PRIVATE`, `MEMBERS` 모두 조회할 수 있다.
- 비소유자는 `visibility=MEMBERS`인 사진만 조회할 수 있다.
- 비소유자가 `PRIVATE` 사진을 조회하면 403을 반환한다.
- 존재하지 않거나 `READY`가 아닌 사진은 404를 반환한다.
- S3 객체 키는 클라이언트 입력값을 사용하지 않고 DynamoDB Photo 메타데이터의 `objectKey`를 사용한다.

### 응답
`imageUrl`은 화면 표시용 S3 Presigned GET URL이며 유효시간은 15분이다.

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

## 사진 다운로드 URL 발급 API

로그인한 사용자가 접근 권한이 있는 사진의 다운로드 URL을 발급받는다.

### 요청
`GET /api/photos/{photoId}/download-url`

### 접근 규칙
- 사진 상세 조회와 동일한 권한 검사를 적용한다.
- 사진 소유자는 PRIVATE, MEMBERS 모두 다운로드할 수 있다.
- 비소유자는 visibility=MEMBERS인 사진만 다운로드할 수 있다.
- 비소유자가 PRIVATE 사진의 다운로드 URL을 요청하면 403을 반환한다.
- 존재하지 않거나 READY가 아닌 사진은 404를 반환한다.
- 다운로드용 S3 Presigned GET URL의 유효시간은 5분이다.
- 다운로드 URL에는 `Content-Disposition: attachment`가 적용되어 브라우저에서 파일 다운로드로 처리된다.
- 다운로드 파일명은 `{photoId}.jpg` 형식을 사용한다.

### 응답
```json
{
  "photoId": "photo-123",
  "downloadUrl": "S3 Presigned GET URL"
}
```

### URL 용도 구분
- `imageUrl`: 상세 화면에서 이미지를 표시하기 위한 URL
- `downloadUrl`: 사용자가 다운로드 버튼을 눌렀을 때 파일 다운로드에 사용하는 URL
- `imageUrl`은 일반 이미지 조회용 Presigned GET URL이고, `downloadUrl`은 `Content-Disposition: attachment`가 적용된 다운로드 전용 Presigned GET URL이다.
- 두 URL은 같은 용도로 사용하지 않는다.

## 사진 업로드 완료 API

로그인한 사용자가 Presigned PUT URL을 통해 S3 업로드를 완료한 뒤, 백엔드에 업로드 완료 검증을 요청한다.

### 요청

`POST /api/photos/{photoId}/complete`

### 검증 규칙

- 요청한 사용자가 해당 사진의 소유자여야 한다.
- Photo 상태가 `PENDING`이어야 한다.
- DynamoDB에 저장된 `objectKey`를 사용해 실제 S3 객체를 조회한다.
- 실제 S3 객체가 존재해야 한다.
- 실제 파일 형식은 `image/jpeg`만 허용한다.
- 실제 파일 크기는 0보다 커야 한다.
- 실제 파일 크기는 최대 10MB까지 허용한다.
- 클라이언트가 전달했던 `contentType`, `size` 값만 신뢰하지 않고 실제 S3 객체 정보를 다시 검증한다.

### 검증 성공

검증에 성공하면 실제 S3 객체의 `contentType`, `size`를 Photo 메타데이터에 반영하고 상태를 다음과 같이 변경한다.

`PENDING` → `READY`

성공 시 `200 OK`를 반환한다.

### 검증 실패

S3 객체가 없거나 실제 파일 검증에 실패한 경우 다음 오류를 반환한다.

`400 Bad Request`

응답 예시:

```json
{
  "code": "UPLOAD_NOT_COMPLETED",
  "message": "업로드가 완료되지 않았거나 파일 검증에 실패했습니다."
}
```

파일 형식 검증 등에 실패해 S3 객체가 존재하는 경우 해당 S3 객체와 `PENDING` Photo 레코드를 삭제한다.

S3 객체가 존재하지 않는 경우 해당 `PENDING` Photo 레코드를 삭제한다.

별도의 `FAILED` 상태는 사용하지 않는다.

### 상태 코드

- `200`: 업로드 완료 검증 성공
- `400`: S3 객체 없음 또는 업로드 완료 검증 실패
  - `UPLOAD_NOT_COMPLETED` code 사용
- `401`: 인증 실패
- `403`: 다른 사용자의 사진에 완료 요청
- `404`: 해당 `photoId`가 존재하지 않음
- `409`: 이미 `READY` 상태이거나 완료 요청과 현재 상태가 충돌함
- `413`: 실제 업로드 파일 크기가 10MB를 초과함
- `500`: 예상하지 못한 서버 내부 오류

### 중복 완료 요청

이미 `READY` 상태인 사진에 다시 완료 요청을 보내면 `409 Conflict`를 반환한다.

프론트엔드는 이 경우 업로드 실패로 안내하지 않고 사진 목록을 다시 조회해 현재 상태를 표시하는 방식으로 처리한다.


## 사진 공개 범위 변경

PATCH /api/photos/{photoId}

요청:
{
  "visibility": "PRIVATE"
}

또는:
{
  "visibility": "MEMBERS"
}

동작:
- 사진 소유자만 변경 가능
- READY 상태의 사진만 변경 가능
- 같은 visibility로 다시 요청해도 200 OK
- 사진 없음: 404
- 소유자가 아님: 403
- PENDING 등 변경 불가능한 상태: 409
- 올바르지 않은 visibility 값: 400

## 사진 삭제

DELETE /api/photos/{photoId}

성공 응답:
{
  "message": "사진이 삭제되었습니다."
}

동작:
- 사진 소유자만 삭제 가능
- S3 객체를 먼저 삭제한 뒤 DynamoDB 메타데이터 삭제
- S3 삭제 실패 시 DynamoDB 데이터는 유지
- S3 삭제 후 DynamoDB 삭제가 실패한 경우 같은 DELETE 요청으로 재시도 가능
- 사진 없음: 404
- 소유자가 아님: 403
