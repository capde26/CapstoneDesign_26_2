# Frontend

바닐라 HTML/CSS/JS로 만든 이미지 갤러리 프론트엔드입니다. 별도 빌드 과정 없이 정적 파일을 그대로 서빙하면 됩니다.

## 페이지 구성

- `login.html` / `signup.html` — 로그인, 회원가입
- `home.html` — 폴더 목록
- `folder.html` — 폴더 내 사진 목록, 업로드, 폴더 이름 수정, 사진 확장/수정/삭제
- `index.html` — 로그인 여부에 따라 login.html 또는 home.html로 리다이렉트

## 백엔드 연결

`js/config.js`의 `API_BASE_URL` 값을 백엔드 서버 주소로 바꿔주세요.

```js
const API_BASE_URL = "http://localhost:8080";
```

인증이 필요한 요청은 `js/api.js`의 `apiFetch()`가 `Authorization: Bearer <accessToken>` 헤더를 자동으로 붙이고, 401 응답을 받으면 `/api/auth/refresh`로 토큰 재발급을 한 번 시도합니다.

## 기대하는 API 스펙

`docs/api`에 정리 예정 (또는 별도 공유 문서 참고). 요약:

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
- 남의 폴더에 들어갔을 땐 업로드 버튼 자체가 보이지 않습니다(프론트에서 `ownerId`로 판단).
- 사진 업로드는 파일 첨부와 이미지 URL 붙여넣기 두 방식을 지원합니다. 같은 엔드포인트에 `Content-Type`만 다르게 보내니, 백엔드에서 두 경우를 모두 받아줘야 합니다.
- `GET /api/folders`가 내려주는 `thumbnailUrl`(폴더 목록에 보이는 대표 이미지)은 **그 폴더의 가장 최근 공개(`isPublic=true`) 사진**이어야 합니다. 비공개 사진이 대표 이미지로 노출되면 안 됩니다. 공개 사진이 하나도 없으면 빈 값으로 내려주세요.
- 사진 수정 모달에는 제목 입력이 없습니다(공개 여부 변경, 이미지 교체만 가능). 이미지를 바꾸지 않고 저장하면 `isPublic`만 담긴 요청이 옵니다.

## 로컬에서 화면만 확인하기 (백엔드 없이)

로그인 화면의 "테스트 계정으로 둘러보기" 버튼을 누르면 `js/mock.js`의 가짜 데이터로 홈/폴더/사진 화면을 확인할 수 있습니다. 실제 백엔드가 붙으면 이 버튼은 지워도 됩니다.
