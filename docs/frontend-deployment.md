# 프론트 웹 호스팅 및 배포 (#28)

## 구성과 주소

Vite의 여러 HTML 페이지를 비공개 S3 버킷에 배포하고 CloudFront 기본 도메인(`https://<distribution>.cloudfront.net`)으로 제공한다.
별도 도메인 구매/ACM 인증서 없이 CloudFront 기본 인증서로 HTTPS를 제공한다. HTTP는 HTTPS로 리디렉션한다.
S3 website endpoint는 사용하지 않는다. Public access block, BucketOwnerEnforced, SSE-S3, 버전 관리를 사용하고,
OAC는 항상 SigV4 서명한다. 버킷 읽기는 해당 배포 SourceArn의 CloudFront에만 허용한다.

HTML은 CachingDisabled/no-store, 해시가 붙은 `/assets/*`는 장기 캐시한다.
SecurityHeadersPolicy로 HSTS, nosniff, X-Frame-Options 등 기본 보안 헤더를 적용한다.
현재 다중 페이지 사이트이므로 존재하지 않는 파일을 index.html로 200 변환하지 않는다.
`/`, `/login.html`, `/signup.html`, `/home.html`, `/folder.html`이 배포 대상이다.
루트 페이지는 세션에 따라 같은 Origin의 login.html/home.html로 이동한다.

로그인은 Amplify USER_SRP_AUTH 방식이며 Cognito Hosted UI/OAuth redirect를 사용하지 않는다.
따라서 callback_urls/logout_urls는 비어 있는 기존 설정을 유지한다. 사용자 풀/클라이언트 재생성이나 Client Secret 추가는 없다.
배포 빌드에서는 개발용 localStorage mockMode를 무시한다. 실제 로그인과 Access Token으로 보호 API를 호출해야 한다.

## 공개 설정과 자동 배포

`terraform output -json frontend`로 주소·버킷·배포 ID·프론트 배포 역할·API·Cognito 식별자를 확인한다.
GitHub repository variables:

| 변수 | 값 |
| --- | --- |
| AWS_REGION | ap-northeast-2 (기존 공통 값) |
| FRONTEND_API_URL | frontend.api_url |
| COGNITO_USER_POOL_ID | frontend.user_pool_id |
| COGNITO_CLIENT_ID | frontend.client_id |
| FRONTEND_URL | frontend.url |
| FRONTEND_BUCKET | frontend.bucket |
| FRONTEND_DISTRIBUTION_ID | frontend.distribution_id |
| FRONTEND_AWS_ROLE_ARN | frontend.deploy_role_arn |

API 주소와 사용자 풀/클라이언트 ID는 공개 연결 설정이다. `configure-frontend.mjs`가 CI에서 무시된 `frontend/js/config.js`를 생성한다.
AWS 키, Client Secret, 비밀번호, 토큰은 프론트에 주입하지 않는다. 로컬 개발자는 기존 config.example.js 복사 방식을 계속 사용할 수 있다.

Frontend Deploy는 PR에서 npm ci/build를 검증하고, develop push에서만 배포한다.
OIDC 전용 역할은 기존 develop subject 신뢰 조건을 재사용하며 프론트 버킷 읽기/업로드와 해당 배포 invalidation만 허용한다.
백엔드 역할/EC2/사진 버킷에 대한 배포 권한은 없다. 장기 AWS 키를 GitHub에 저장하지 않는다.

배포 순서: 빌드 artifact → 해시 asset 업로드 → HTML 업로드 → HTML invalidation 완료 대기 → HTTPS 페이지 확인.
이전 asset을 삭제하지 않아 열린 브라우저 탭과 이전 HTML 복구를 지원한다. 동시 배포는 직렬화한다.
HTML 여러 파일의 업로드는 원자적이지 않으며 실패한 경우 이전 성공 artifact의 HTML을 다시 업로드한다.
빌드 artifact 보관은 14일이고 S3 버전도 남는다. 복구 시 동일 절차로 asset을 먼저 게시한 뒤 HTML을 게시하고 invalidation한다.
장기 보관 asset·비현재 버전 정리는 보존할 릴리스와 복구 기간을 확인한 후 별도로 진행한다.

## CORS 및 최초 적용 순서

Terraform이 CloudFront Origin을 API Gateway와 사진 S3의 허용 목록에 추가한다. 기존 localhost 주소는 유지한다.
백엔드 CORS는 `CORS_ALLOWED_ORIGINS`의 정확한 Origin 목록을 사용한다.
Backend Deploy가 FRONTEND_URL을 검증해 기존 localhost 주소와 함께 새 컨테이너에 전달한다. 환경 파일의 비밀값은 변경하지 않는다.
Origin wildcard를 사용하지 않으며 JWT 검증은 그대로 유지한다.

1. 로컬 테스트·Terraform plan을 확인한다. `infra/iam/issue28-operator-policy.json`은 작업자의 CloudFront 추가 권한 검토용이다.
2. Terraform 적용으로 버킷·CloudFront·전용 역할과 CORS를 생성한다. 전파까지 수 분이 걸릴 수 있다.
3. Terraform 출력의 공개 값을 위 GitHub 변수에 설정한다.
4. PR을 develop에 병합한다. 프론트 배포와 백엔드 CORS 배포가 모두 성공해야 한다.
5. HTTPS 페이지, HTTP 리디렉션, S3 직접 접근 거부, API/S3 CORS, 사용자 로그인과 보호 API 호출을 확인한다.

CloudFront 작업 권한은 배포 ID가 생성되기 전 계정 내 distribution/* 범위를 사용한다.
최초 생성 후 관리자와 기존 배포 ID로의 권한 축소 또는 작업 정책 회수를 검토한다.
S3·CloudFront 데이터 전송/요청·저장 및 invalidation은 사용량에 따라 비용이 발생한다. 별도 유료 도메인·Shield Advanced·WAF 구독은 구성하지 않는다.
CloudFront 기본 DDoS 보호를 사용하며 고급 L7 차단은 별도 범위다.
CloudFront 원본 요청 로그는 토큰/URL query 저장 가능성을 고려해 이번 범위에서 켜지 않는다. API·앱·사진 접근 감사는 #27 구성을 계속 사용한다.

## 검증 상태

프론트 npm ci/build와 백엔드 test/bootJar, Terraform validate를 통과했다.
배포 런타임 의존성 npm audit --omit=dev 결과 0건. 기존 개발용 도구 의존성에는 3건이 있으며 이번 변경은 버전 업그레이드를 포함하지 않는다.
2026-10-16 실제 적용:

- 웹 주소: **https://d1r1zz2d2pdook.cloudfront.net**
- CloudFront: `E2FJYLBEKFQNJZ`, S3: `capstone-gallery-dev-frontend-967307910041`.
- 승인 후 `CapstoneIssue28Frontend` 관리형 작업 정책을 tthungjun에 연결했다. 기존 CloudFront 배포는 없었다.
- Terraform apply: **10 added, 2 changed, 0 destroyed**. 적용 후 plan: **No changes**.
- [프론트 배포](https://github.com/capde26/CapstoneDesign_26_2/actions/runs/38893418857), [백엔드 CORS 배포](https://github.com/capde26/CapstoneDesign_26_2/actions/runs/38893418773) 성공.
- HTTP는 301 HTTPS 이동, HTTPS 로그인 HTML은 200/no-store, HSTS/nosniff/SAMEORIGIN 확인.
- 배포된 index.html을 S3 URL로 직접 조회하면 403. CloudFront 경유로만 정적 파일 조회 가능.
- 실제 Chrome에서 `/` → `/login.html`, 로그인 폼 표시, mockMode=1이어도 비인증 `/home.html` → 로그인 이동 확인. JS 오류 없음.
- 후속 production 빌드에서 개발용 테스트 로그인 버튼이 숨겨진 것을 Chrome과 실제 HTTPS HTML에서 확인.
- 사진 S3에 새 Origin의 PUT 사전 요청 200, 정확한 Allow-Origin 확인.
- 새 웹 Origin의 API preflight 200, 브라우저에서 API `/health` 200, 보호 `/api/folders` 무토큰 401 확인.
- [마무리 프론트 배포](https://github.com/capde26/CapstoneDesign_26_2/actions/runs/38894961356) HTTPS 페이지 검사 성공.
- 배포 화면의 개발용 테스트 로그인 버튼은 production에서 숨기고 Vite dev에서만 표시한다.
- 사용자가 새 HTTPS 주소에서 실제 Cognito 로그인 성공을 확인했다. 같은 시각대 CloudWatch API 접근 로그에서 CORS OPTIONS 200과 인증된 보호 경로 요청 200을 확인해, 웹 주소 로그인 및 보호 API 호출 완료 기준을 검증했다. 사용자 비밀번호나 토큰은 수집하지 않았다.

참고: [CloudFront OAC](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-restricting-access-to-s3.html),
[관리형 캐시 정책](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/using-managed-cache-policies.html),
[응답 보안 헤더](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/using-managed-response-headers-policies.html).
