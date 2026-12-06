// 공통 fetch 래퍼. 인증은 auth.js(Amplify)가 관리하며, 여기서는 Access Token만 붙인다.
// Access Token 자동 갱신은 Amplify SDK가 처리하므로 별도 refresh 로직이 필요 없다.

import { API_BASE_URL } from "./config.js";
import { getAccessToken, logout } from "./auth.js";
import { isMockMode, mockApiFetch } from "./mock.js";

export async function apiFetch(path, { method = "GET", body, isForm = false, skipAuth = false } = {}) {
  if (isMockMode()) {
    return mockApiFetch(path, { method, body, isForm });
  }

  const headers = {};
  if (!isForm) headers["Content-Type"] = "application/json";
  if (!skipAuth) {
    const token = await getAccessToken();
    if (token) headers["Authorization"] = `Bearer ${token}`;
  }

  let res;
  try {
    res = await fetch(`${API_BASE_URL}${path}`, {
      method,
      headers,
      body: body ? (isForm ? body : JSON.stringify(body)) : undefined,
    });
  } catch (e) {
    throw new Error("서버에 연결할 수 없습니다. 백엔드가 아직 준비되지 않았을 수 있습니다.");
  }

  if (res.status === 401 && !skipAuth) {
    await logout();
    window.location.href = "login.html";
    throw new Error("로그인이 만료되었습니다.");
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
