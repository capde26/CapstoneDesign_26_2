// Cognito 로그인/로그아웃/세션 관리. Hosted UI·OAuth 콜백은 쓰지 않는다 (docs/auth.md).
// 자체 로그인 화면에서 Amplify Auth SDK(USER_SRP_AUTH)로 직접 로그인한다.
// mock 모드(localStorage.mockMode=1)일 때는 Cognito를 아예 호출하지 않고 로그인된 것으로 취급한다
// (백엔드/폴더·사진 API가 아직 없을 때 화면만 개발하기 위한 개발용 우회 경로).

import { Amplify } from "aws-amplify";
import {
  signUp as amplifySignUp,
  confirmSignUp as amplifyConfirmSignUp,
  resendSignUpCode,
  signIn as amplifySignIn,
  confirmSignIn,
  fetchAuthSession,
  fetchUserAttributes,
  signOut as amplifySignOut,
  getCurrentUser,
} from "aws-amplify/auth";
import { COGNITO_CONFIG } from "./config.js";
import { isMockMode, MOCK_USER } from "./mock.js";

Amplify.configure({
  Auth: {
    Cognito: {
      userPoolId: COGNITO_CONFIG.userPoolId,
      userPoolClientId: COGNITO_CONFIG.userPoolClientId,
    },
  },
});

// 이메일이 곧 Cognito 로그인 아이디(username)다 (docs/auth.md).
// 010-1234-5678 / 01012345678 -> +821012345678. 형식이 맞지 않으면 null.
export function toE164KoreanPhone(input) {
  const digits = String(input).replace(/[\s-]/g, "");
  if (/^\+82\d{9,10}$/.test(digits)) return digits;
  if (/^0\d{9,10}$/.test(digits)) return `+82${digits.slice(1)}`;
  return null;
}

export async function signup(email, password, name, phoneNumberE164) {
  return amplifySignUp({
    username: email,
    password,
    options: {
      userAttributes: {
        email,
        name: name.trim(),
        phone_number: phoneNumberE164,
      },
    },
  });
}

export async function getCurrentUserName() {
  if (isMockMode()) return MOCK_USER.name;
  try {
    const attributes = await fetchUserAttributes();
    return attributes.name || "";
  } catch (e) {
    return "";
  }
}

export async function confirmSignupCode(email, code) {
  return amplifyConfirmSignUp({ username: email, confirmationCode: code });
}

export async function resendSignupCode(email) {
  return resendSignUpCode({ username: email });
}

export async function login(email, password) {
  return amplifySignIn({
    username: email,
    password,
    options: { authFlowType: "USER_SRP_AUTH" },
  });
}

// 관리자 초대 계정의 최초 로그인처럼 CONFIRM_SIGN_IN_WITH_NEW_PASSWORD_REQUIRED 단계가 오면 사용
export async function completeNewPassword(newPassword) {
  return confirmSignIn({ challengeResponse: newPassword });
}

export async function logout() {
  if (isMockMode()) {
    localStorage.removeItem("mockMode");
    return;
  }
  await amplifySignOut();
}

export async function getAccessToken() {
  if (isMockMode()) return null;
  try {
    const session = await fetchAuthSession();
    return session.tokens?.accessToken?.toString() ?? null;
  } catch (e) {
    return null;
  }
}

export async function getCurrentUserId() {
  if (isMockMode()) return MOCK_USER.userId;
  try {
    const { userId } = await getCurrentUser();
    return userId;
  } catch (e) {
    return null;
  }
}

export async function isLoggedIn() {
  if (isMockMode()) return true;
  return !!(await getAccessToken());
}

export async function requireLogin() {
  if (!(await isLoggedIn())) {
    window.location.href = "login.html";
  }
}
