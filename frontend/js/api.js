// 토큰 저장/조회 + 공통 fetch 래퍼 (401 시 refresh 후 1회 재시도)

const TOKEN_KEYS = {
  access: "accessToken",
  refresh: "refreshToken",
  userId: "userId",
};

function getAccessToken() {
  return localStorage.getItem(TOKEN_KEYS.access);
}

function getRefreshToken() {
  return localStorage.getItem(TOKEN_KEYS.refresh);
}

function getUserId() {
  return localStorage.getItem(TOKEN_KEYS.userId);
}

function setTokens({ accessToken, refreshToken, userId }) {
  if (accessToken) localStorage.setItem(TOKEN_KEYS.access, accessToken);
  if (refreshToken) localStorage.setItem(TOKEN_KEYS.refresh, refreshToken);
  if (userId !== undefined) localStorage.setItem(TOKEN_KEYS.userId, userId);
}

function clearTokens() {
  localStorage.removeItem(TOKEN_KEYS.access);
  localStorage.removeItem(TOKEN_KEYS.refresh);
  localStorage.removeItem(TOKEN_KEYS.userId);
  localStorage.removeItem("mockMode");
}

// 백엔드 없이 화면만 확인할 때 쓰는 개발용 모드. login.html의 "테스트 계정으로 둘러보기" 버튼으로 켜짐.
function isMockMode() {
  try {
    return localStorage.getItem("mockMode") === "1";
  } catch (e) {
    return false;
  }
}

function isLoggedIn() {
  return !!getAccessToken();
}

function requireLogin() {
  if (!isLoggedIn()) {
    window.location.href = "login.html";
  }
}

async function refreshAccessToken() {
  const refreshToken = getRefreshToken();
  if (!refreshToken) return false;

  const res = await fetch(`${API_BASE_URL}/api/auth/refresh`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ refreshToken }),
  });

  if (!res.ok) return false;

  const data = await res.json();
  setTokens({ accessToken: data.accessToken, refreshToken: data.refreshToken });
  return true;
}

/**
 * 인증이 필요한 API 호출용 fetch 래퍼.
 * body가 FormData면 Content-Type을 직접 지정하지 않는다(브라우저가 boundary 포함해서 세팅).
 */
async function apiFetch(path, { method = "GET", body, isForm = false, skipAuth = false } = {}) {
  if (isMockMode()) {
    return mockApiFetch(path, { method, body, isForm });
  }

  const headers = {};
  if (!isForm) headers["Content-Type"] = "application/json";
  if (!skipAuth) {
    const token = getAccessToken();
    if (token) headers["Authorization"] = `Bearer ${token}`;
  }

  const doFetch = () =>
    fetch(`${API_BASE_URL}${path}`, {
      method,
      headers,
      body: body ? (isForm ? body : JSON.stringify(body)) : undefined,
    });

  let res = await doFetch();

  if (res.status === 401 && !skipAuth) {
    const refreshed = await refreshAccessToken();
    if (refreshed) {
      headers["Authorization"] = `Bearer ${getAccessToken()}`;
      res = await doFetch();
    } else {
      clearTokens();
      window.location.href = "login.html";
      throw new Error("로그인이 만료되었습니다.");
    }
  }

  let data = null;
  try {
    data = await res.json();
  } catch (e) {
    // 응답 body가 없는 경우
  }

  if (!res.ok) {
    const message = (data && data.message) || `요청 실패 (${res.status})`;
    const err = new Error(message);
    err.status = res.status;
    err.data = data;
    throw err;
  }

  return data;
}
