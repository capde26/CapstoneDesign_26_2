if (isLoggedIn()) {
  window.location.href = "home.html";
}

const form = document.getElementById("signup-form");
const formError = document.getElementById("form-error");
const submitBtn = document.getElementById("submit-btn");

const loginIdInput = document.getElementById("loginId");
const checkIdBtn = document.getElementById("check-id-btn");
const loginIdHint = document.getElementById("loginId-hint");
let loginIdChecked = false;

const passwordInput = document.getElementById("password");
const passwordConfirmInput = document.getElementById("passwordConfirm");
const passwordHint = document.getElementById("password-hint");

const emailInput = document.getElementById("email");
const sendEmailBtn = document.getElementById("send-email-btn");
const verificationCodeInput = document.getElementById("verificationCode");
const verifyEmailBtn = document.getElementById("verify-email-btn");
const resendEmailBtn = document.getElementById("resend-email-btn");
const emailHint = document.getElementById("email-hint");
const emailTimerEl = document.getElementById("email-timer");

let emailVerified = false;
let timerInterval = null;

function setHint(el, message, ok) {
  el.textContent = message;
  el.className = "field-hint " + (ok ? "ok" : "error");
}

// ---------- 아이디 중복 확인 ----------
checkIdBtn.addEventListener("click", async () => {
  const loginId = loginIdInput.value.trim();
  if (!loginId) return;

  checkIdBtn.disabled = true;
  try {
    const data = await apiFetch(`/api/auth/check-login-id?loginId=${encodeURIComponent(loginId)}`, {
      skipAuth: true,
    });
    loginIdChecked = !!data.isAvailable;
    setHint(loginIdHint, data.message || (loginIdChecked ? "사용 가능한 아이디입니다." : "이미 사용중인 아이디입니다."), loginIdChecked);
  } catch (err) {
    loginIdChecked = false;
    setHint(loginIdHint, err.message || "확인에 실패했습니다.", false);
  } finally {
    checkIdBtn.disabled = false;
  }
});

loginIdInput.addEventListener("input", () => {
  loginIdChecked = false;
  loginIdHint.textContent = "";
});

// ---------- 비밀번호 확인 ----------
function checkPasswordMatch() {
  if (!passwordConfirmInput.value) {
    passwordHint.textContent = "";
    return;
  }
  const match = passwordInput.value === passwordConfirmInput.value;
  setHint(passwordHint, match ? "비밀번호가 일치합니다." : "비밀번호가 일치하지 않습니다.", match);
}
passwordInput.addEventListener("input", checkPasswordMatch);
passwordConfirmInput.addEventListener("input", checkPasswordMatch);

// ---------- 이메일 인증 ----------
function startTimer(seconds) {
  clearInterval(timerInterval);
  let remaining = seconds;
  updateTimerLabel(remaining);
  timerInterval = setInterval(() => {
    remaining -= 1;
    updateTimerLabel(remaining);
    if (remaining <= 0) {
      clearInterval(timerInterval);
      verificationCodeInput.disabled = true;
      verifyEmailBtn.disabled = true;
      setHint(emailHint, "인증 시간이 만료되었습니다. 재전송해주세요.", false);
    }
  }, 1000);
}

function updateTimerLabel(remaining) {
  const m = Math.floor(remaining / 60);
  const s = remaining % 60;
  emailTimerEl.textContent = `${m}:${String(s).padStart(2, "0")}`;
}

async function sendVerificationEmail() {
  const email = emailInput.value.trim();
  if (!email) return;

  sendEmailBtn.disabled = true;
  resendEmailBtn.disabled = true;
  try {
    const data = await apiFetch("/api/auth/email/send", {
      method: "POST",
      body: { email },
      skipAuth: true,
    });
    emailVerified = false;
    verificationCodeInput.disabled = false;
    verificationCodeInput.value = "";
    verifyEmailBtn.disabled = false;
    resendEmailBtn.disabled = false;
    setHint(emailHint, data.message || "인증 코드를 발송했습니다.", true);
    startTimer(data.expiresIn || 180);
  } catch (err) {
    setHint(emailHint, err.message || "인증 메일 발송에 실패했습니다.", false);
    sendEmailBtn.disabled = false;
  }
}

sendEmailBtn.addEventListener("click", sendVerificationEmail);
resendEmailBtn.addEventListener("click", sendVerificationEmail);

emailInput.addEventListener("input", () => {
  emailVerified = false;
  clearInterval(timerInterval);
  emailTimerEl.textContent = "";
  verificationCodeInput.disabled = true;
  verifyEmailBtn.disabled = true;
  resendEmailBtn.disabled = true;
  emailHint.textContent = "";
});

verifyEmailBtn.addEventListener("click", async () => {
  const email = emailInput.value.trim();
  const verificationCode = verificationCodeInput.value.trim();
  if (!verificationCode) return;

  verifyEmailBtn.disabled = true;
  try {
    const data = await apiFetch("/api/auth/email/verify", {
      method: "POST",
      body: { email, verificationCode },
      skipAuth: true,
    });
    emailVerified = !!data.isEmailVerified;
    setHint(emailHint, data.message || (emailVerified ? "이메일 인증이 완료되었습니다." : "인증에 실패했습니다."), emailVerified);
    if (emailVerified) {
      clearInterval(timerInterval);
      verificationCodeInput.disabled = true;
      resendEmailBtn.disabled = true;
    }
  } catch (err) {
    emailVerified = false;
    setHint(emailHint, err.message || "인증에 실패했습니다.", false);
  } finally {
    verifyEmailBtn.disabled = false;
  }
});

// ---------- 회원가입 제출 ----------
form.addEventListener("submit", async (e) => {
  e.preventDefault();
  formError.textContent = "";

  if (!loginIdChecked) {
    formError.textContent = "아이디 중복 확인을 해주세요.";
    return;
  }
  if (passwordInput.value.length < 8) {
    formError.textContent = "비밀번호는 8자리 이상이어야 합니다.";
    return;
  }
  if (passwordInput.value !== passwordConfirmInput.value) {
    formError.textContent = "비밀번호가 일치하지 않습니다.";
    return;
  }
  if (!emailVerified) {
    formError.textContent = "이메일 인증을 완료해주세요.";
    return;
  }

  submitBtn.disabled = true;
  try {
    await apiFetch("/api/auth/signup", {
      method: "POST",
      body: {
        loginId: loginIdInput.value.trim(),
        password: passwordInput.value,
        name: document.getElementById("name").value.trim(),
        studentId: document.getElementById("studentId").value.trim(),
        email: emailInput.value.trim(),
        phoneNumber: document.getElementById("phoneNumber").value.trim(),
      },
      skipAuth: true,
    });

    alert("회원가입이 완료되었습니다. 로그인해주세요.");
    window.location.href = "login.html";
  } catch (err) {
    formError.textContent = err.message || "회원가입에 실패했습니다.";
  } finally {
    submitBtn.disabled = false;
  }
});
