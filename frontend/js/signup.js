// Cognito 자가 가입 (docs/auth.md): 이메일 = 로그인 아이디.
// signUp -> 이메일 인증 코드 수신 -> confirmSignUp -> 로그인.

import { isLoggedIn, signup, confirmSignupCode, resendSignupCode, toE164KoreanPhone } from "./auth.js";

if (await isLoggedIn()) {
  window.location.href = "home.html";
}

const signupForm = document.getElementById("signup-form");
const formError = document.getElementById("form-error");
const submitBtn = document.getElementById("submit-btn");

const emailInput = document.getElementById("email");
const passwordInput = document.getElementById("password");
const passwordConfirmInput = document.getElementById("passwordConfirm");
const passwordHint = document.getElementById("password-hint");

const confirmForm = document.getElementById("confirm-form");
const confirmCodeInput = document.getElementById("confirmationCode");
const confirmError = document.getElementById("confirm-error");
const confirmBtn = document.getElementById("confirm-submit-btn");
const resendBtn = document.getElementById("resend-btn");

let pendingEmail = "";

function checkPasswordMatch() {
  if (!passwordConfirmInput.value) {
    passwordHint.textContent = "";
    return;
  }
  const match = passwordInput.value === passwordConfirmInput.value;
  passwordHint.textContent = match ? "비밀번호가 일치합니다." : "비밀번호가 일치하지 않습니다.";
  passwordHint.className = "field-hint " + (match ? "ok" : "error");
}
passwordInput.addEventListener("input", checkPasswordMatch);
passwordConfirmInput.addEventListener("input", checkPasswordMatch);

signupForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  formError.textContent = "";

  const email = emailInput.value.trim();
  const password = passwordInput.value;
  const name = document.getElementById("name").value.trim();
  const phoneNumberE164 = toE164KoreanPhone(document.getElementById("phoneNumber").value);

  if (!name) {
    formError.textContent = "이름을 입력해주세요.";
    return;
  }
  if (!phoneNumberE164) {
    formError.textContent = "전화번호 형식이 올바르지 않습니다. (예: 010-1234-5678)";
    return;
  }
  if (password !== passwordConfirmInput.value) {
    formError.textContent = "비밀번호가 일치하지 않습니다.";
    return;
  }

  submitBtn.disabled = true;
  try {
    await signup(email, password, name, phoneNumberE164);
    pendingEmail = email;
    signupForm.classList.add("hidden");
    confirmForm.classList.remove("hidden");
  } catch (err) {
    formError.textContent = err.message || "회원가입에 실패했습니다.";
  } finally {
    submitBtn.disabled = false;
  }
});

confirmForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  confirmError.textContent = "";

  const code = confirmCodeInput.value.trim();
  if (!code) return;

  confirmBtn.disabled = true;
  try {
    await confirmSignupCode(pendingEmail, code);
    alert("회원가입이 완료되었습니다. 로그인해주세요.");
    window.location.href = "login.html";
  } catch (err) {
    confirmError.textContent = err.message || "인증에 실패했습니다.";
  } finally {
    confirmBtn.disabled = false;
  }
});

resendBtn.addEventListener("click", async () => {
  resendBtn.disabled = true;
  confirmError.textContent = "";
  try {
    await resendSignupCode(pendingEmail);
    confirmError.textContent = "인증 코드를 다시 보냈습니다.";
    confirmError.className = "form-error ok";
  } catch (err) {
    confirmError.textContent = err.message || "재전송에 실패했습니다.";
    confirmError.className = "form-error";
  } finally {
    resendBtn.disabled = false;
  }
});
