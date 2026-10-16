import { login, completeNewPassword, isLoggedIn } from "./auth.js";

if (await isLoggedIn()) {
  window.location.href = "home.html";
}

const form = document.getElementById("login-form");
const errorEl = document.getElementById("form-error");
const submitBtn = document.getElementById("submit-btn");

const newPasswordForm = document.getElementById("new-password-form");
const newPasswordErrorEl = document.getElementById("new-password-error");
const newPasswordSubmitBtn = document.getElementById("new-password-submit-btn");

function handleSignInResult(result) {
  if (result.isSignedIn) {
    window.location.href = "home.html";
    return;
  }
  if (result.nextStep?.signInStep === "CONFIRM_SIGN_IN_WITH_NEW_PASSWORD_REQUIRED") {
    form.classList.add("hidden");
    newPasswordForm.classList.remove("hidden");
    return;
  }
  throw new Error(`추가 인증이 필요합니다: ${result.nextStep?.signInStep || "알 수 없음"}`);
}

form.addEventListener("submit", async (e) => {
  e.preventDefault();
  errorEl.textContent = "";
  submitBtn.disabled = true;

  const email = document.getElementById("email").value.trim();
  const password = document.getElementById("password").value;

  try {
    const result = await login(email, password);
    handleSignInResult(result);
  } catch (err) {
    errorEl.textContent = err.message || "로그인에 실패했습니다.";
  } finally {
    submitBtn.disabled = false;
  }
});

newPasswordForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  newPasswordErrorEl.textContent = "";

  const newPassword = document.getElementById("new-password").value;
  const confirm = document.getElementById("new-password-confirm").value;
  if (newPassword !== confirm) {
    newPasswordErrorEl.textContent = "새 비밀번호가 일치하지 않습니다.";
    return;
  }

  newPasswordSubmitBtn.disabled = true;
  try {
    const result = await completeNewPassword(newPassword);
    handleSignInResult(result);
  } catch (err) {
    newPasswordErrorEl.textContent = err.message || "비밀번호 설정에 실패했습니다.";
  } finally {
    newPasswordSubmitBtn.disabled = false;
  }
});

if (import.meta.env.DEV) {
  document.getElementById("development-tools").classList.remove("hidden");
  document.getElementById("mock-login-btn").addEventListener("click", () => {
    localStorage.setItem("mockMode", "1");
    window.location.href = "home.html";
  });
}
