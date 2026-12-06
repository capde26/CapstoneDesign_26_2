# Frontend

HTML/CSS/JS + Vite로 번들링하는 정적 프론트엔드입니다. (이슈 #3: 프로젝트 초기 설정 및 공통 화면 구성)

> **스코프 안내**: 로그인/로그아웃(이슈 #11)은 Amplify Auth SDK로 Cognito와 직접 연동합니다 (`docs/auth.md` 참고, OAuth Hosted UI·콜백 방식 아님). 회원가입 화면(`signup.html`)은 아직 옛 커스텀 백엔드 API를 호출하도록 남아 있어 별도 이슈에서 Cognito `signUp`/`confirmSignUp`으로 다시 작성해야 합니다. 업로드(presigned URL)·다운로드 URL 발급은 이슈 #22/#18에서 실제 스펙에 맞게 다시 정리될 예정입니다.

## 실행 방법

필요 버전: Node.js 18 이상, npm 9 이상 (`package.json`의 `engines` 필드로 고정)

```bash
cd frontend
npm install
npm run dev     # Vite 개발 서버, http://localhost:5500 에서 확인
```

## 빌드 방법

```bash
npm run build     # dist/ 에 정적 산출물 생성
npm run preview    # 빌드 결과를 5500 포트로 미리보기
```

## 환경변수

`.env` 대신 `js/config.js`가 그 역할을 합니다.

```bash
cp frontend/js/config.example.js frontend/js/config.js
```

`js/config.js`는 개발자마다 다를 수 있어 git에 커밋하지 않습니다(`.gitignore`). `API_BASE_URL`만 본인 백엔드 주소로 맞추면 됩니다. `COGNITO_CONFIG`(User Pool ID/Client ID)는 `docs/auth.md`에 있는 공개 연결 설정값으로, 팀 전체가 동일하게 씁니다.

## 페이지 구성 (라우팅)

- `login.html` / `signup.html` — 로그인, 회원가입
- `home.html` — 갤러리 목록
- `folder.html` — 갤러리 상세 (사진 목록, 업로드, 수정/삭제)
- `index.html` — 로그인 여부에 따라 `login.html` 또는 `home.html`로 리다이렉트

인증이 필요한 화면(`home.html`, `folder.html`)은 상단에 사용자 이름·로그아웃 버튼이 있는 공통 헤더를 공유합니다.

## 인증 (`js/auth.js`)

Amplify Auth SDK로 Cognito User Pool에 직접 로그인합니다 (`USER_SRP_AUTH`, `docs/auth.md`).

- `login(email, password)` / `completeNewPassword(newPassword)` — 로그인, 초대 계정 최초 로그인 시 새 비밀번호 설정 challenge 처리
- `logout()`, `isLoggedIn()`, `requireLogin()`, `getAccessToken()`, `getCurrentUserId()`
- Access Token 자동 갱신은 Amplify SDK가 처리하므로 별도 refresh 로직이 없습니다.
- 토큰은 Amplify가 관리하며 콘솔/로그에 출력하지 않습니다.

## 공통 API 모듈 / 오류 처리

`js/api.js`가 공통 fetch 래퍼(`apiFetch`)를 제공합니다.

- 요청마다 `getAccessToken()`으로 받은 Cognito Access Token을 `Authorization: Bearer <accessToken>`으로 자동 첨부
- 401 응답 시 로그아웃 후 로그인 화면으로 이동
- 실패한 요청은 `Error`를 던지며 `err.message`(서버 메시지 또는 기본 문구), `err.status`(HTTP 상태 코드)를 담고 있어 각 화면에서 동일한 방식으로 에러 문구를 보여줌

## 임시 응답으로 개발하기 (백엔드 없이)

로그인 화면의 "테스트 계정으로 둘러보기" 버튼을 누르면 Cognito를 거치지 않고 `js/mock.js`가 로컬에만 저장되는 가짜 데이터로 응답합니다. 폴더/사진 API 백엔드가 준비되기 전까지 화면 이동·업로드·수정·삭제 흐름을 전부 확인할 수 있고, 실제 백엔드가 붙으면 `js/api.js`의 `isMockMode()` 분기만 신경 쓰면 됩니다(버튼을 지우면 자동으로 안 쓰임).

## 참고: 현재 임시 API 스펙 (재정리 예정)

로그인/로그아웃은 이제 Cognito 직접 연동이라 아래 표에서 제외했습니다. 사진 관련 엔드포인트(상세/목록/업로드/수정)는 백엔드 팀이 공유한 스펙을 반영한 것이고, 폴더는 **사용자당 1개**(folderId = 사용자 Cognito sub, 폴더 이름 = 사용자명)로 확정되어 폴더 생성/이름수정 기능은 없습니다. 폴더 목록(`GET /api/folders`)은 모든 유저의 폴더를 반환하며 응답은 `folderId, folderName, ownerId, ownerName, thumbnailUrl`입니다.

| 기능 | Method | Endpoint | Auth |
|---|---|---|---|
| 로그인 상태 확인 (프로필) | GET | `/api/auth/me` | USER |
| 폴더 목록 조회 (모든 유저 폴더) | GET | `/api/folders` | USER |
| 폴더 내 사진 목록 조회 | GET | `/api/folders/{folderId}/photos?page=&size=` | USER |
| 사진 상세 조회 | GET | `/api/photos/{photoId}` | USER |
| 사진 업로드 (파일) | POST | `/api/folders/{folderId}/photos` (multipart, `file`) | USER |
| 사진 업로드 (링크) | POST | `/api/folders/{folderId}/photos` (JSON, `imageUrl`) | USER |
| 사진 수정 (공개 범위, 이미지 교체) | PATCH | `/api/photos/{photoId}` (multipart `file` 또는 JSON `imageUrl`/`visibility`만) | USER (소유자만) |
| 사진 삭제 | DELETE | `/api/photos/{photoId}` | USER (소유자만) |

- 공개 범위는 `visibility` 필드(`"PRIVATE"` / `"MEMBERS"`)로 관리합니다. 폴더 단위가 아니라 **사진 단위**로 설정됩니다.
- 사진은 `status` 필드(`"READY"` 등)를 가지며, 본인 폴더에서도 `READY` 상태인 사진만 보여줘야 합니다.
- 사진 수정/삭제는 업로더 본인만 가능하고, 제3자는 `visibility: "MEMBERS"`인 사진만 조회할 수 있어야 합니다.
- 남의 폴더에 들어갔을 땐 업로드 버튼 자체가 보이지 않습니다(프론트에서 `ownerId`로 판단 — 서버 권한 검사를 대체하지 않으니 백엔드에서도 반드시 403 처리 필요).
- `GET /api/folders`의 `thumbnailUrl`은 그 폴더의 가장 최근 공개(`visibility: "MEMBERS"`) 사진이어야 합니다. 없으면 빈 값.
