import { Amplify } from "aws-amplify";
import {
  signUp,
  confirmSignUp,
  signIn,
  fetchAuthSession,
  signOut,
} from "aws-amplify/auth";
import { cognitoUserPoolsTokenProvider } from "aws-amplify/auth/cognito";
import { sharedInMemoryStorage } from "aws-amplify/utils";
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

cognitoUserPoolsTokenProvider.setKeyValueStorage(sharedInMemoryStorage);

const verifier = CognitoJwtVerifier.create({
  userPoolId: USER_POOL_ID,
  clientId: CLIENT_ID,
  tokenUse: "access",
});

try {
  const email = (
    await input({ message: "새로 가입할 이메일:" })
  ).trim();

  const userPassword = await password({
    message: "사용할 비밀번호:",
    mask: "*",
  });

  const confirmation = await password({
    message: "비밀번호 확인:",
    mask: "*",
  });

  if (userPassword !== confirmation) {
    throw new Error("비밀번호가 일치하지 않습니다.");
  }

  const registered = await signUp({
    username: email,
    password: userPassword,
    options: {
      userAttributes: { email },
    },
  });

  if (
    registered.isSignUpComplete ||
    registered.nextStep.signUpStep !== "CONFIRM_SIGN_UP"
  ) {
    throw new Error("예상한 이메일 인증 대기 상태가 아닙니다.");
  }

  console.log("회원가입 요청 성공: 이메일 인증 대기");

  // 인증 전에는 로그인 완료 및 토큰 발급이 불가능해야 합니다.
  let blocked = false;

  try {
    const before = await signIn({
      username: email,
      password: userPassword,
      options: { authFlowType: "USER_SRP_AUTH" },
    });

    blocked =
      !before.isSignedIn &&
      before.nextStep.signInStep === "CONFIRM_SIGN_UP";
  } catch (error) {
    if (error.name !== "UserNotConfirmedException") {
      throw error;
    }
    blocked = true;
  }

  const beforeSession = await fetchAuthSession();

  if (!blocked || beforeSession.tokens) {
    throw new Error("이메일 인증 전 로그인 차단 검증 실패");
  }

  console.log("이메일 인증 전 로그인 차단 확인");

  const code = await password({
    message: "메일로 받은 인증 코드:",
    mask: "*",
  });

  const confirmed = await confirmSignUp({
    username: email,
    confirmationCode: code.trim(),
  });

  if (!confirmed.isSignUpComplete) {
    throw new Error("가입 확인이 완료되지 않았습니다.");
  }

  console.log("이메일 인증 및 가입 완료");

  const signedIn = await signIn({
    username: email,
    password: userPassword,
    options: { authFlowType: "USER_SRP_AUTH" },
  });

  if (!signedIn.isSignedIn) {
    throw new Error(
      `추가 로그인 단계: ${signedIn.nextStep.signInStep}`
    );
  }

  const session = await fetchAuthSession();
  const accessToken = session.tokens?.accessToken;

  if (!accessToken) {
    throw new Error("Access Token이 없습니다.");
  }

  await verifier.verify(accessToken.toString());
  console.log("인증 후 로그인 및 Access Token 검증 성공");

  await signOut();

  const afterSession = await fetchAuthSession();
  if (afterSession.tokens) {
    throw new Error("로그아웃 후 로컬 세션이 남아 있습니다.");
  }

  console.log("SDK 로그아웃 및 로컬 세션 제거 확인");
} catch (error) {
  console.error(
    "검증 실패:",
    error instanceof Error ? error.message : "알 수 없는 오류"
  );
  process.exitCode = 1;
} finally {
  await sharedInMemoryStorage.clear();
}
