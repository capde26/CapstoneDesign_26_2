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
프론트엔드 연동을 위한 CORS 설정은 추후 적용

## 환경변수

필요한 환경변수는 .env.example 참고
- SERVER_PORT
- AWS_REGION
- S3_BUCKET_NAME
- DYNAMODB_FOLDERS_TABLE_NAME
- DYNAMODB_PHOTOS_TABLE_NAME


## 공통 오류 응답

백엔드에서 처리되지 않은 오류가 발생하면 다음 형식으로 응답:
{
  "code": "INTERNAL_SERVER_ERROR",
  "message": "서버 내부 오류가 발생했습니다."
}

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