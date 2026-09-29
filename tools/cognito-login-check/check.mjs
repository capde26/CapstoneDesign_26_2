import { Amplify } from "aws-amplify";
import {
  signIn,
  confirmSignIn,
  fetchAuthSession,
  signOut,
} from "aws-amplify/auth";
import { cognitoUserPoolsTokenProvider } from "aws-amplify/auth/cognito";
import { sharedInMemoryStorage as inMemoryStorage } from "aws-amplify/utils";
import { CognitoJwtVerifier } from "aws-jwt-verify";
import { input, password } from "@inquirer/prompts";

const USER_POOL_ID = "ap-northeast-2_68sgPm4Nm";
const CLIENT_ID = "2vvl64f3947phdo8brqbn6fph4";

Amplify.configure({
  Auth: {
    Cognito: {
      userPoolId: USER_POOL_ID,
      userPoolClientId: CLIENT_ID,
    },
  },
});

cognitoUserPoolsTokenProvider.setKeyValueStorage(inMemoryStorage);

const verifier = CognitoJwtVerifier.create({
  userPoolId: USER_POOL_ID,
  clientId: CLIENT_ID,
  tokenUse: "access",
});

try {
  const email = await input({ message: "본인 이메일:" });

  let result = await signIn({
    username: email.trim(),
    password: await password({
      message: "비밀번호 (최초 로그인은 메일의 임시 비밀번호):",
      mask: "*",
    }),
    options: {
      authFlowType: "USER_SRP_AUTH",
    },
  });

  if (
    result.nextStep.signInStep ===
    "CONFIRM_SIGN_IN_WITH_NEW_PASSWORD_REQUIRED"
  ) {
    console.log("최초 로그인입니다. 새 비밀번호를 설정합니다.");
    console.log("12자 이상, 대문자·소문자·숫자·특수문자 포함");

    const newPassword = await password({
      message: "새 비밀번호:",
      mask: "*",
    });

    const confirmation = await password({
      message: "새 비밀번호 확인:",
      mask: "*",
    });

    if (newPassword !== confirmation) {
      throw new Error("새 비밀번호가 일치하지 않습니다.");
    }

    result = await confirmSignIn({
      challengeResponse: newPassword,
    });
  }

  if (!result.isSignedIn) {
    throw new Error(
      `추가 인증 단계가 필요합니다: ${result.nextStep.signInStep}`
    );
  }

  console.log("로그인 성공");

  const session = await fetchAuthSession();
  const accessToken = session.tokens?.accessToken;

  if (!accessToken) {
    throw new Error("Access Token이 없습니다.");
  }

  await verifier.verify(accessToken.toString());
  console.log("Access Token 발급 및 서명·발급자·클라이언트·만료 검증 성공");

  const refreshed = await fetchAuthSession({ forceRefresh: true });

  if (!refreshed.tokens?.accessToken) {
    throw new Error("갱신된 Access Token이 없습니다.");
  }

  await verifier.verify(refreshed.tokens.accessToken.toString());
  console.log("토큰 갱신 및 검증 성공");

  await signOut();

  const afterSignOut = await fetchAuthSession();
  if (afterSignOut.tokens) {
    throw new Error("로그아웃 후에도 로컬 세션이 남아 있습니다.");
  }

  console.log("SDK 로그아웃 및 로컬 세션 제거 확인");
} catch (error) {
  console.error(
    "검증 실패:",
    error instanceof Error ? error.message : "알 수 없는 오류"
  );
  process.exitCode = 1;
} finally {
  await inMemoryStorage.clear();
}
