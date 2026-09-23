requireLogin();

if (isMockMode()) {
  document.getElementById("mock-badge").style.display = "inline-block";
}

const grid = document.getElementById("folder-grid");
const emptyState = document.getElementById("empty-state");
const userNameEl = document.getElementById("user-name-el");

document.getElementById("logout-btn").addEventListener("click", async () => {
  try {
    await apiFetch("/api/auth/logout", {
      method: "POST",
      body: { refreshToken: getRefreshToken() },
    });
  } catch (e) {
    // 무시하고 로컬 토큰만 정리
  }
  clearTokens();
  window.location.href = "login.html";
});

function escapeHtml(str) {
  const div = document.createElement("div");
  div.textContent = str ?? "";
  return div.innerHTML;
}

function renderFolders(folders) {
  grid.innerHTML = "";

  if (!folders || folders.length === 0) {
    emptyState.style.display = "block";
    return;
  }
  emptyState.style.display = "none";

  folders.forEach((folder) => {
    const card = document.createElement("div");
    card.className = "folder-card";
    card.innerHTML = `
      <div class="thumb-wrap">
        ${
          folder.thumbnailUrl
            ? `<img src="${escapeHtml(folder.thumbnailUrl)}" alt="${escapeHtml(folder.folderName)}" />`
            : ""
        }
        <span class="count-badge">${folder.photoCount ?? 0}</span>
      </div>
      <div class="meta">
        <div class="folder-name">${escapeHtml(folder.folderName)}</div>
        <div class="folder-date">${escapeHtml(folder.ownerName || "")}</div>
      </div>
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
  try {
    const data = await apiFetch("/api/folders");
    renderFolders(data.folders || data);
  } catch (err) {
    grid.innerHTML = "";
    emptyState.textContent = err.message || "폴더 목록을 불러오지 못했습니다.";
    emptyState.style.display = "block";
  }
}

const newFolderModal = document.getElementById("new-folder-modal-overlay");
const newFolderNameInput = document.getElementById("new-folder-name");
const newFolderErrorEl = document.getElementById("new-folder-error");
const newFolderCreateBtn = document.getElementById("new-folder-create-btn");

function openNewFolderModal() {
  newFolderNameInput.value = "";
  newFolderErrorEl.textContent = "";
  newFolderModal.classList.remove("hidden");
  newFolderNameInput.focus();
}

function closeNewFolderModal() {
  newFolderModal.classList.add("hidden");
}

document.getElementById("new-folder-btn").addEventListener("click", openNewFolderModal);
document.getElementById("new-folder-cancel-btn").addEventListener("click", closeNewFolderModal);
newFolderModal.addEventListener("click", (e) => {
  if (e.target === newFolderModal) closeNewFolderModal();
});
newFolderNameInput.addEventListener("keydown", (e) => {
  if (e.key === "Enter") newFolderCreateBtn.click();
});

newFolderCreateBtn.addEventListener("click", async () => {
  const folderName = newFolderNameInput.value.trim();
  if (!folderName) {
    newFolderErrorEl.textContent = "폴더 이름을 입력해주세요.";
    return;
  }

  newFolderCreateBtn.disabled = true;
  try {
    await apiFetch("/api/folders", {
      method: "POST",
      body: { folderName },
    });
    closeNewFolderModal();
    loadFolders();
  } catch (err) {
    newFolderErrorEl.textContent = err.message || "폴더 생성에 실패했습니다.";
  } finally {
    newFolderCreateBtn.disabled = false;
  }
});

loadMe();
loadFolders();
