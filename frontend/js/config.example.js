// 환경변수 예시 파일입니다. 이 프로젝트는 Vite로 번들링하지만 .env 대신
// 이 파일을 복사해서 실제 설정 파일로 씁니다.
//
//   cp js/config.example.js js/config.js
//
// js/config.js는 개발자마다 다를 수 있어 git에 커밋하지 않습니다(.gitignore 처리됨).

export const API_BASE_URL = "http://localhost:8080";

// Cognito 연결 정보 (docs/auth.md 참고). 인프라 팀이 공개 연결 설정이라고 확인한 값이라
// 비밀정보가 아니며, 팀 전체가 동일한 값을 씁니다. 비밀번호/토큰 원문과는 다릅니다.
export const COGNITO_CONFIG = {
  region: "ap-northeast-2",
  userPoolId: "ap-northeast-2_68sgPm4Nm",
  userPoolClientId: "2vvl64f3947phdo8brqbn6fph4",
};
