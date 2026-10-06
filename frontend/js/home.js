import { requireLogin, logout, getCurrentUserId } from "./auth.js";
import { apiFetch } from "./api.js";
import { isMockMode } from "./mock.js";

await requireLogin();

if (isMockMode()) {
  document.getElementById("mock-badge").style.display = "inline-block";
}

const grid = document.getElementById("folder-grid");
const emptyState = document.getElementById("empty-state");
const userNameEl = document.getElementById("user-name-el");

document.getElementById("logout-btn").addEventListener("click", async () => {
  await logout();
  window.location.href = "login.html";
});

function escapeHtml(str) {
  const div = document.createElement("div");
  div.textContent = str ?? "";
  return div.innerHTML;
}

function renderFolders(folders, currentUserId) {
  grid.innerHTML = "";

  if (!folders || folders.length === 0) {
    emptyState.textContent = "아직 표시할 갤러리가 없습니다.";
    emptyState.style.display = "block";
    return;
  }
  emptyState.style.display = "none";

  // 내 갤러리를 맨 앞에 둔다.
  const sorted = [...folders].sort(
    (a, b) => Number(b.ownerId === currentUserId) - Number(a.ownerId === currentUserId)
  );

  sorted.forEach((folder) => {
    const isMine = !!currentUserId && folder.ownerId === currentUserId;
    const card = document.createElement("div");
    card.className = "folder-card";
    card.innerHTML = `
      <div class="thumb-wrap">
        ${
          folder.thumbnailUrl
            ? `<img src="${escapeHtml(folder.thumbnailUrl)}" alt="${escapeHtml(folder.folderName)}" />`
            : `<div class="thumb-placeholder">🖼</div>`
        }
        ${isMine ? `<span class="mine-badge">내 갤러리</span>` : ""}
      </div>
      <div class="meta">
        <div class="folder-name">${escapeHtml(folder.folderName)}</div>      </div>
    `;
    card.addEventListener("click", () => {
      const query = new URLSearchParams({
        id: folder.folderId,
        name: folder.folderName || "",
        ownerId: folder.ownerId || "",
      });
      window.location.href = `folder.html?${query.toString()}`;
    });
    grid.appendChild(card);
  });
}

async function loadMe() {
  try {
    const me = await apiFetch("/api/auth/me");
    userNameEl.textContent = me.name || "";
  } catch (e) {
    // 상단 이름 표시 실패는 무시
  }
}

async function loadFolders() {
  grid.innerHTML = "";
  emptyState.textContent = "불러오는 중...";
  emptyState.style.display = "block";
  try {
    const [data, currentUserId] = await Promise.all([apiFetch("/api/folders"), getCurrentUserId()]);
    renderFolders(data.folders || data, currentUserId);
  } catch (err) {
    grid.innerHTML = "";
    emptyState.textContent = err.message || "폴더 목록을 불러오지 못했습니다.";
    emptyState.style.display = "block";
  }
}

loadMe();
loadFolders();
