# API Gateway JWT 인증 및 CORS

## 인증 구성

- 기존 Cognito 사용자 풀과 웹 앱 클라이언트 사용
- 프론트 로그인 방식: Amplify USER\_SRP\_AUTH
- 토큰 전달: Authorization: Bearer \<Access Token\>
- JWT Authorizer의 issuer: 기존 Cognito 사용자 풀 발급자
- JWT Authorizer의 audience: 기존 웹 앱 클라이언트 ID
- 보호 라우트 요구 scope: aws.cognito.signin.user.admin

기존 SDK 로그인에서 발급하는 Access Token의 scope를 사용한다.
이 scope는 사진 소유권이나 서비스 관리자 권한을 의미하지 않는다.

API Gateway JWT Authorizer는 임의의 token\_use 조건을 직접 검사하지 않는다.
라우트의 scope 검사로 일반적인 Cognito ID Token 사용을 제한하며,
백엔드의 token\_use 및 사용자별 데이터 권한 검증은 별도로 유지한다.

## 라우트

| 라우트 | 인증 | 백엔드 경로 |
|---|---|---|
| GET /health | 공개 | /health |
| GET /auth/health | JWT 필수 | /health |
| ANY /{proxy+} | JWT 필수 | 원래 요청 경로 |

GET /health는 ALB 상태 확인과 공개 가용성 확인을 위해 의도적으로 공개한다.
GET /auth/health는 인증과 전체 연결을 확인하는 개발 환경 검증용 경로다.

새로운 개별 서비스 라우트는 프록시 라우트보다 우선할 수 있으므로,
추가할 때 해당 라우트의 JWT 설정을 확인한다.

## CORS

- 허용 Origin:
  - http://localhost:5500
  - http://127.0.0.1:5500
- 허용 메서드: GET, POST, PUT, PATCH, DELETE, OPTIONS
- 허용 헤더: authorization, content-type
- allow\_credentials: false
- 사전 요청 캐시: 300초
- 사전 요청은 API Gateway가 처리한다.

배포된 프론트 주소는 api\_allowed\_origins에 별도로 추가한다.
CORS는 브라우저의 응답 접근 정책이며 사용자 인증을 대체하지 않는다.

## 검증 결과

- [v] 공개 GET /health: 200
- [v] 무토큰 GET /auth/health: 401
- [v] 잘못된 토큰 GET /auth/health: 401
- [v] 무토큰 GET /folders: 401
- [v] 허용 Origin 사전 요청: 성공 및 CORS 헤더 확인
- [v] 미허용 Origin 사전 요청: 해당 Origin 허용 헤더 없음
- [v] 실제 로그인 후 브라우저 GET /auth/health: 200
- [v] 최종 terraform plan: No changes

## 검증 범위

현재 배포한 백엔드의 /health를 이용해 인증과 연결을 검증했다.
사진·폴더 기능 및 S3·DynamoDB 실제 접근은 별도 검증 대상이다.
비밀번호와 토큰 원문은 검증 기록에 포함하지 않는다.