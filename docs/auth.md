# Cognito 인증 구성

## 인증 방식

- 자체 디자인한 화면에서 Amplify Auth SDK 사용
- 로그인: USER_SRP_AUTH
- 이메일을 로그인 아이디로 사용
- 이메일 인증을 완료하면 누구나 회원가입 가능
- Client Secret 사용 안 함
- OAuth Hosted UI 및 콜백 방식 사용 안 함

## 연결 정보

- 리전: ap-northeast-2
- User Pool ID: ap-northeast-2_68sgPm4Nm
- Client ID: 2vvl64f3947phdo8brqbn6fph4
- Issuer: https://cognito-idp.ap-northeast-2.amazonaws.com/ap-northeast-2_68sgPm4Nm

위 값은 공개 연결 설정이다.
비밀번호, AWS 액세스 키, 토큰 원문은 문서에 기록하지 않는다.

## 회원가입 및 로그인

1. 이메일·비밀번호 입력
2. signUp으로 가입 요청
3. 이메일 인증 코드 수신
4. confirmSignUp으로 가입 확인
5. signIn으로 로그인
6. fetchAuthSession으로 Access Token 조회
7. API 요청에 Authorization: Bearer <Access Token> 전달

인증 코드 재전송에는 resendSignUpCode를 사용한다.
인증을 완료하지 않은 사용자는 이메일 인증 화면으로 안내한다.

## 비밀번호 및 토큰

- 비밀번호: 12자 이상, 대문자·소문자·숫자·특수문자 포함
- Access Token: 15분
- ID Token: 15분
- Refresh Token: 1일
- 토큰 갱신: SDK 사용
- 로그아웃: signOut 사용

관리자 초대 계정은 최초 로그인 시 비밀번호 변경이 필요하다.
기존 팀원 3명은 변경을 완료했다.

## API 인증 및 권한

- 사용자 식별자는 sub 사용
- API 인증에는 Access Token 사용
- API 인증 계층에서 서명, 발급자, 만료,
  token_use=access, client_id를 검증
- 사진 소유권 등 서비스 권한은 백엔드에서 별도 확인
- SDK 인증 토큰에 OAuth의 openid/email/profile scope를 요구하지 않음

## 검증 도구

위치: tools/cognito-login-check

- check.mjs: 로그인, 토큰 검증·갱신, 로그아웃 확인
- signup-check.mjs: 가입, 이메일 인증 전 로그인 차단,
  인증 후 로그인·토큰 검증 확인

Node.js 요구 버전: `>=23.5.0 || ^22.13.0 || ^20.17.0`

아래 명령은 `tools/cognito-login-check`에서 실행한다.
User Pool ID와 Client ID는 각 스크립트 상단에서 설정한다.

실행 방법:

    npm ci
    node check.mjs
    node signup-check.mjs

signup-check.mjs는 실제 계정을 생성하므로 미등록 이메일을 사용한다.

## 검증 결과

- [v] 팀원 3명 로그인 및 Access Token 검증
- [v] 토큰 갱신 성공
- [v] SDK 로그아웃 및 로컬 세션 제거 확인
- [v] 신규 사용자 가입 및 인증 메일 수신
- [v] 이메일 인증 전 로그인 차단
- [v] 이메일 인증 후 로그인 및 Access Token 검증
- [v] 최종 terraform plan에서 No changes 확인

## 검증 기록 기준

작업자는 팀원 3명의 최초 비밀번호 변경과 신규 계정의 가입·로그인 성공을 확인했다.
위 세부 체크리스트는 각 스크립트의 성공 메시지와 최종 plan 결과를 확인한 뒤 기록한다.
검증 도구는 토큰을 메모리에만 보관하며 비밀번호와 토큰 원문을 출력하지 않는다.
프론트 화면 연동 및 실제 서비스 API 권한 검증은 후속 작업에서 수행한다.
