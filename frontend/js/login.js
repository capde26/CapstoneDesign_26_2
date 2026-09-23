const form = document.getElementById("login-form");
const errorEl = document.getElementById("form-error");
const submitBtn = document.getElementById("submit-btn");

// 이미 로그인되어 있으면 바로 홈으로
if (isLoggedIn()) {
  window.location.href = "home.html";
}

form.addEventListener("submit", async (e) => {
  e.preventDefault();
  errorEl.textContent = "";
  submitBtn.disabled = true;

  const loginId = document.getElementById("loginId").value.trim();
  const password = document.getElementById("password").value;

  try {
    const data = await apiFetch("/api/auth/login", {
      method: "POST",
      body: { loginId, password },
      skipAuth: true,
    });

    setTokens({
      accessToken: data.accessToken,
      refreshToken: data.refreshToken,
      userId: data.userId,
    });

    window.location.href = "home.html";
  } catch (err) {
    errorEl.textContent = err.message || "로그인에 실패했습니다.";
  } finally {
    submitBtn.disabled = false;
  }
});

document.getElementById("mock-login-btn").addEventListener("click", () => {
  localStorage.setItem("mockMode", "1");
  setTokens({
    accessToken: "mock-access-token",
    refreshToken: "mock-refresh-token",
    userId: MOCK_USER.userId,
  });
  window.location.href = "home.html";
});
