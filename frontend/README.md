# Frontend

바닐라 HTML/CSS/JS로 만든 정적 프론트엔드입니다. 번들러 없이 정적 파일을 그대로 서빙합니다. (이슈 #3: 프로젝트 초기 설정 및 공통 화면 구성)

> **스코프 안내**: 이 문서/코드는 이슈 #3(초기 설정 + 공통 화면 + 임시 응답)까지의 결과물입니다. 로그인 방식(현재는 아이디/비밀번호 폼)은 이슈 #11에서 Cognito 연동으로, 사진 도메인 모델(현재는 폴더 여러 개)은 이슈 #16/#22/#23에서 "내 사진 목록 + 회원 공개 사진" 구조에 맞게 다시 정리될 예정입니다. 지금은 화면 이동과 임시 응답(`js/mock.js`) 확인용으로 봐주세요.

## 실행 방법

필요 버전: Node.js 18 이상, npm 9 이상 (`package.json`의 `engines` 필드로 고정)

```bash
cd frontend
npm install   # 현재 의존성은 없지만, package-lock.json 기준으로 버전을 고정해둡니다
npm start     # = node serve.js, http://localhost:5500 에서 확인
```

Node 없이 확인하려면 `frontend/index.html`을 정적 서버(VSCode Live Server 등)로 열어도 됩니다. `fetch`를 쓰기 때문에 `file://`로 직접 여는 건 권장하지 않습니다.

## 빌드 방법

별도 빌드 과정이 없습니다. 트랜스파일/번들링 없는 순수 HTML/CSS/JS라 `frontend/` 폴더 자체가 배포 산출물입니다.

## 환경변수

번들러가 없어 `.env`를 코드에서 직접 읽을 수 없습니다. 대신 `js/config.js`가 그 역할을 합니다.

```bash
cp frontend/js/config.example.js frontend/js/config.js
```

`js/config.js`는 개발자마다 다를 수 있어 git에 커밋하지 않습니다(`.gitignore`). `js/config.example.js`를 참고해서 `API_BASE_URL`을 본인 백엔드 주소로 맞추면 됩니다.

## 페이지 구성 (라우팅)

- `login.html` / `signup.html` — 로그인, 회원가입
- `home.html` — 갤러리 목록
- `folder.html` — 갤러리 상세 (사진 목록, 업로드, 수정/삭제)
- `index.html` — 로그인 여부에 따라 `login.html` 또는 `home.html`로 리다이렉트

인증이 필요한 화면(`home.html`, `folder.html`)은 상단에 사용자 이름·로그아웃 버튼이 있는 공통 헤더를 공유합니다.

## 공통 API 모듈 / 오류 처리

`js/api.js`가 공통 fetch 래퍼(`apiFetch`)를 제공합니다.

- 토큰 저장/조회, 로그인 여부 확인(`isLoggedIn`, `requireLogin`)
- 요청마다 `Authorization: Bearer <accessToken>` 자동 첨부
- 401 응답 시 `/api/auth/refresh`로 토큰 재발급을 한 번 시도하고, 그래도 실패하면 로그인 화면으로 이동
- 실패한 요청은 `Error`를 던지며 `err.message`(서버 메시지 또는 기본 문구), `err.status`(HTTP 상태 코드)를 담고 있어 각 화면에서 동일한 방식으로 에러 문구를 보여줌

## 임시 응답으로 개발하기 (백엔드 없이)

로그인 화면의 "테스트 계정으로 둘러보기" 버튼을 누르면 `js/mock.js`가 로컬에만 저장되는 가짜 데이터로 응답합니다. 실제 백엔드가 준비되기 전까지 화면 이동·업로드·수정·삭제 흐름을 전부 확인할 수 있고, 실제 백엔드가 붙으면 `js/api.js`의 `isMockMode()` 분기만 신경 쓰면 됩니다(버튼을 지우면 자동으로 안 쓰임).

## 참고: 현재 임시 API 스펙 (재정리 예정)

아래는 지금 화면이 기대하고 있는 임시 스펙입니다. 이슈 #11(Cognito)·#16·#22(presigned URL 업로드)·#23이 진행되면 이 표는 실제 백엔드 스펙에 맞게 다시 작성됩니다.

| 기능 | Method | Endpoint | Auth |
|---|---|---|---|
| 회원가입 | POST | `/api/auth/signup` | 불필요 |
| 아이디 중복 확인 | GET | `/api/auth/check-login-id?loginId=` | 불필요 |
| 이메일 인증 메일 발송 | POST | `/api/auth/email/send` | 불필요 |
| 이메일 인증 확인 | POST | `/api/auth/email/verify` | 불필요 |
| 로그인 | POST | `/api/auth/login` | 불필요 |
| 토큰 재발급 | POST | `/api/auth/refresh` | Refresh Token |
| 로그아웃 | POST | `/api/auth/logout` | USER |
| 로그인 상태 확인 | GET | `/api/auth/me` | USER |
| 폴더 목록 조회 | GET | `/api/folders` | USER |
| 폴더 생성 | POST | `/api/folders` | USER |
| 폴더 이름 수정 | PATCH | `/api/folders/{folderId}` | USER (소유자만) |
| 폴더 내 사진 목록 조회 | GET | `/api/folders/{folderId}/photos?page=&size=` | USER |
| 사진 상세 조회 | GET | `/api/photos/{photoId}` | USER |
| 사진 업로드 (파일) | POST | `/api/folders/{folderId}/photos` (multipart, `file`) | USER |
| 사진 업로드 (링크) | POST | `/api/folders/{folderId}/photos` (JSON, `imageUrl`) | USER |
| 사진 수정 (공개 여부, 이미지 교체) | PATCH | `/api/photos/{photoId}` (multipart `file` 또는 JSON `imageUrl`/`isPublic`만) | USER (소유자만) |
| 사진 삭제 | DELETE | `/api/photos/{photoId}` | USER (소유자만) |

- 사용자는 폴더를 여러 개 만들 수 있지만, 공개/비공개(`isPublic`)는 폴더 단위가 아니라 **사진 단위**로만 설정됩니다.
- 사진 수정/삭제는 업로더 본인만 가능하고, 제3자는 `isPublic=true`인 사진만 조회할 수 있어야 합니다.
- 남의 폴더에 들어갔을 땐 업로드 버튼 자체가 보이지 않습니다(프론트에서 `ownerId`로 판단 — 서버 권한 검사를 대체하지 않으니 백엔드에서도 반드시 403 처리 필요).
- `GET /api/folders`의 `thumbnailUrl`은 그 폴더의 가장 최근 공개 사진이어야 합니다. 공개 사진이 없으면 빈 값.
