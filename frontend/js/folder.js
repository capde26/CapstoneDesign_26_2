import { requireLogin, logout, getCurrentUserId } from "./auth.js";
import { getCurrentUserName } from "./auth.js";
import { apiFetch } from "./api.js";
import { isMockMode } from "./mock.js";

await requireLogin();

if (isMockMode()) {
  document.getElementById("mock-badge").style.display = "inline-block";
}

const params = new URLSearchParams(window.location.search);
const folderId = params.get("id");
const folderNameFromQuery = params.get("name") || "";
const folderOwnerId = params.get("ownerId") || "";

if (!folderId) {
  window.location.href = "home.html";
}

const currentUserId = await getCurrentUserId();
const isFolderOwner = folderOwnerId && currentUserId && folderOwnerId === currentUserId;

const folderTitleEl = document.getElementById("folder-title");
const renameBtn = document.getElementById("rename-btn");
const uploadBtn = document.getElementById("upload-btn");
const grid = document.getElementById("photo-grid");
const emptyState = document.getElementById("empty-state");
const paginationEl = document.getElementById("pagination");
const userNameEl = document.getElementById("user-name-el");

let currentPage = 1;
const PAGE_SIZE = 8;
let totalPages = 1;

folderTitleEl.textContent = folderNameFromQuery || "Photo";
if (isFolderOwner) {
  renameBtn.style.display = "inline-flex";
} else {
  uploadBtn.style.display = "none";
}

document.getElementById("logout-btn").addEventListener("click", async () => {
  await logout();
  window.location.href = "login.html";
});

async function loadMe() {
  try {
    userNameEl.textContent = await getCurrentUserName();
  } catch (e) {}
}
loadMe();

// ---------- 폴더 이름 수정 ----------
const renameFolderModal = document.getElementById("rename-folder-modal-overlay");
const renameFolderInput = document.getElementById("rename-folder-input");
const renameFolderErrorEl = document.getElementById("rename-folder-error");
const renameFolderSaveBtn = document.getElementById("rename-folder-save-btn");

function openRenameFolderModal() {
  renameFolderInput.value = folderTitleEl.textContent;
  renameFolderErrorEl.textContent = "";
  renameFolderModal.classList.remove("hidden");
  renameFolderInput.focus();
}

function closeRenameFolderModal() {
  renameFolderModal.classList.add("hidden");
}

renameBtn.addEventListener("click", openRenameFolderModal);
document.getElementById("rename-folder-cancel-btn").addEventListener("click", closeRenameFolderModal);
renameFolderModal.addEventListener("click", (e) => {
  if (e.target === renameFolderModal) closeRenameFolderModal();
});
renameFolderInput.addEventListener("keydown", (e) => {
  if (e.key === "Enter") renameFolderSaveBtn.click();
});

renameFolderSaveBtn.addEventListener("click", async () => {
  const newName = renameFolderInput.value.trim();
  if (!newName) {
    renameFolderErrorEl.textContent = "폴더 이름을 입력해주세요.";
    return;
  }

  renameFolderSaveBtn.disabled = true;
  try {
    const data = await apiFetch(`/api/folders/${encodeURIComponent(folderId)}`, {
      method: "PATCH",
      body: { folderName: newName },
    });
    folderTitleEl.textContent = data.folderName || newName;
    closeRenameFolderModal();
  } catch (err) {
    renameFolderErrorEl.textContent = err.message || "폴더 이름 수정에 실패했습니다.";
  } finally {
    renameFolderSaveBtn.disabled = false;
  }
});

// ---------- 사진 목록 ----------
function escapeHtml(str) {
  const div = document.createElement("div");
  div.textContent = str ?? "";
  return div.innerHTML;
}

function renderPhotos(photos) {
  grid.innerHTML = "";
  if (!photos || photos.length === 0) {
    emptyState.style.display = "block";
    return;
  }
  emptyState.style.display = "none";

  photos.forEach((photo) => {
    const cell = document.createElement("div");
    cell.className = "photo-cell";
    cell.innerHTML = `
      ${photo.isPublic === false ? `<span class="private-badge">비공개</span>` : ""}
      <img src="${escapeHtml(photo.thumbnailUrl || photo.imageUrl)}" alt="" />
    `;
    cell.addEventListener("click", () => openPhotoModal(photo.photoId));
    grid.appendChild(cell);
  });
}

function renderPagination() {
  paginationEl.innerHTML = "";
  if (totalPages <= 1) return;

  const prev = document.createElement("button");
  prev.textContent = "<";
  prev.disabled = currentPage <= 1;
  prev.addEventListener("click", () => goToPage(currentPage - 1));
  paginationEl.appendChild(prev);

  for (let p = 1; p <= totalPages; p++) {
    const btn = document.createElement("button");
    btn.textContent = p;
    if (p === currentPage) btn.classList.add("active");
    btn.addEventListener("click", () => goToPage(p));
    paginationEl.appendChild(btn);
  }

  const next = document.createElement("button");
  next.textContent = ">";
  next.disabled = currentPage >= totalPages;
  next.addEventListener("click", () => goToPage(currentPage + 1));
  paginationEl.appendChild(next);
}

function goToPage(page) {
  currentPage = page;
  loadPhotos();
}

async function loadPhotos() {
  try {
    const data = await apiFetch(
      `/api/folders/${encodeURIComponent(folderId)}/photos?page=${currentPage}&size=${PAGE_SIZE}`
    );
    renderPhotos(data.photos);
    totalPages = data.totalPages || 1;
    renderPagination();
  } catch (err) {
    grid.innerHTML = "";
    emptyState.textContent = err.message || "사진을 불러오지 못했습니다.";
    emptyState.style.display = "block";
  }
}
loadPhotos();

// ---------- 업로드 ----------
const uploadPopover = document.getElementById("upload-popover");
const uploadTabs = document.getElementById("upload-tabs");
const uploadFilePanel = document.getElementById("upload-file-panel");
const uploadLinkPanel = document.getElementById("upload-link-panel");
const uploadDrop = document.getElementById("upload-drop");
const uploadFileInput = document.getElementById("upload-file-input");
const uploadFilenameEl = document.getElementById("upload-filename");
const uploadLinkInput = document.getElementById("upload-link-input");
const uploadPastedImageNameEl = document.getElementById("upload-pasted-image-name");
const uploadErrorEl = document.getElementById("upload-error");
const uploadSubmitBtn = document.getElementById("upload-submit-btn");
let uploadVisibility = true;
let uploadMode = "file";
let selectedUploadFile = null;
let pastedImageFile = null;

uploadBtn.addEventListener("click", () => {
  uploadPopover.classList.toggle("hidden");
});

document.addEventListener("click", (e) => {
  if (!uploadPopover.contains(e.target) && e.target !== uploadBtn) {
    uploadPopover.classList.add("hidden");
  }
});

uploadPopover.querySelectorAll(".visibility-toggle button").forEach((btn) => {
  btn.addEventListener("click", () => {
    uploadPopover.querySelectorAll(".visibility-toggle button").forEach((b) => b.classList.remove("active"));
    btn.classList.add("active");
    uploadVisibility = btn.dataset.visibility === "true";
  });
});

uploadTabs.querySelectorAll("button").forEach((btn) => {
  btn.addEventListener("click", () => {
    uploadTabs.querySelectorAll("button").forEach((b) => b.classList.remove("active"));
    btn.classList.add("active");
    uploadMode = btn.dataset.tab;
    uploadFilePanel.style.display = uploadMode === "file" ? "block" : "none";
    uploadLinkPanel.style.display = uploadMode === "link" ? "block" : "none";
    uploadErrorEl.textContent = "";
  });
});

uploadDrop.addEventListener("click", () => uploadFileInput.click());
uploadFileInput.addEventListener("change", () => {
  selectedUploadFile = uploadFileInput.files[0] || null;
  uploadFilenameEl.textContent = selectedUploadFile ? selectedUploadFile.name : "";
});

// 인터넷에서 이미지를 "복사"해서 링크 입력창에 그대로 붙여넣는 경우(URL 텍스트가 아니라 이미지 데이터) 처리
uploadLinkInput.addEventListener("paste", (e) => {
  const items = e.clipboardData && e.clipboardData.items;
  if (!items) return;

  for (const item of items) {
    if (item.type && item.type.startsWith("image/")) {
      e.preventDefault();
      const file = item.getAsFile();
      if (file) {
        pastedImageFile = file;
        uploadLinkInput.value = "";
        uploadPastedImageNameEl.textContent = `📎 이미지가 첨부되었습니다 (${file.name || "clipboard-image"})`;
      }
      return;
    }
  }
});

uploadLinkInput.addEventListener("input", () => {
  if (pastedImageFile) {
    pastedImageFile = null;
    uploadPastedImageNameEl.textContent = "";
  }
});

function resetUploadForm() {
  selectedUploadFile = null;
  pastedImageFile = null;
  uploadFileInput.value = "";
  uploadFilenameEl.textContent = "";
  uploadLinkInput.value = "";
  uploadPastedImageNameEl.textContent = "";
}

uploadSubmitBtn.addEventListener("click", async () => {
  uploadErrorEl.textContent = "";

  let body;
  let isForm;

  if (uploadMode === "file") {
    if (!selectedUploadFile) {
      uploadErrorEl.textContent = "업로드할 파일을 선택해주세요.";
      return;
    }
    body = new FormData();
    body.append("file", selectedUploadFile);
    body.append("isPublic", uploadVisibility);
    isForm = true;
  } else if (pastedImageFile) {
    // URL 텍스트가 아니라 이미지 자체를 붙여넣은 경우 -> 파일 업로드와 동일하게 전송
    body = new FormData();
    body.append("file", pastedImageFile);
    body.append("isPublic", uploadVisibility);
    isForm = true;
  } else {
    const imageUrl = uploadLinkInput.value.trim();
    if (!imageUrl) {
      uploadErrorEl.textContent = "이미지 URL을 입력하거나, 복사한 이미지를 붙여넣어주세요.";
      return;
    }
    body = { imageUrl, isPublic: uploadVisibility };
    isForm = false;
  }

  uploadSubmitBtn.disabled = true;
  try {
    await apiFetch(`/api/folders/${encodeURIComponent(folderId)}/photos`, {
      method: "POST",
      body,
      isForm,
    });
    uploadPopover.classList.add("hidden");
    resetUploadForm();
    currentPage = 1;
    loadPhotos();
  } catch (err) {
    uploadErrorEl.textContent = err.message || "업로드에 실패했습니다.";
  } finally {
    uploadSubmitBtn.disabled = false;
  }
});

// ---------- 사진 확장 모달 ----------
const photoModalOverlay = document.getElementById("photo-modal-overlay");
const photoModalImg = document.getElementById("photo-modal-img");
const photoModalTitle = document.getElementById("photo-modal-title");
const photoModalVisibility = document.getElementById("photo-modal-visibility");
const photoModalClose = document.getElementById("photo-modal-close");
const settingsWrap = document.getElementById("settings-wrap");
const settingsBtn = document.getElementById("settings-btn");
const settingsMenu = document.getElementById("settings-menu");
const editPhotoBtn = document.getElementById("edit-photo-btn");
const deletePhotoBtn = document.getElementById("delete-photo-btn");

let currentPhoto = null;

async function openPhotoModal(photoId) {
  try {
    const photo = await apiFetch(`/api/photos/${encodeURIComponent(photoId)}`);
    currentPhoto = photo;

    photoModalImg.src = photo.imageUrl;
    photoModalImg.alt = photo.title || "";
    photoModalTitle.textContent = photo.title || "";
    photoModalVisibility.textContent = photo.isPublic ? "공개" : "비공개";

    const isOwner = currentUserId && photo.uploaderId === currentUserId;
    settingsWrap.style.display = isOwner ? "block" : "none";
    settingsMenu.classList.remove("open");

    photoModalOverlay.classList.remove("hidden");
  } catch (err) {
    alert(err.message || "사진을 불러오지 못했습니다.");
  }
}

function closePhotoModal() {
  photoModalOverlay.classList.add("hidden");
  currentPhoto = null;
}

photoModalClose.addEventListener("click", closePhotoModal);
photoModalOverlay.addEventListener("click", (e) => {
  if (e.target === photoModalOverlay) closePhotoModal();
});

settingsBtn.addEventListener("click", (e) => {
  e.stopPropagation();
  settingsMenu.classList.toggle("open");
});
document.addEventListener("click", (e) => {
  if (!settingsWrap.contains(e.target)) settingsMenu.classList.remove("open");
});

deletePhotoBtn.addEventListener("click", async () => {
  if (!currentPhoto) return;
  if (!confirm("이 사진을 삭제하시겠습니까?")) return;

  try {
    await apiFetch(`/api/photos/${encodeURIComponent(currentPhoto.photoId)}`, { method: "DELETE" });
    closePhotoModal();
    loadPhotos();
  } catch (err) {
    alert(err.message || "삭제에 실패했습니다.");
  }
});

// ---------- 사진 수정 모달 (업로드 모달과 동일한 UI: 탭 + 공개여부 토글) ----------
const editModalOverlay = document.getElementById("edit-modal-overlay");
const editVisibilityToggle = document.getElementById("edit-visibility-toggle");
const editUploadTabs = document.getElementById("edit-upload-tabs");
const editFilePanel = document.getElementById("edit-file-panel");
const editLinkPanel = document.getElementById("edit-link-panel");
const editUploadDrop = document.getElementById("edit-upload-drop");
const editFileInput = document.getElementById("edit-file-input");
const editFilenameEl = document.getElementById("edit-filename");
const editLinkInput = document.getElementById("edit-link-input");
const editPastedImageNameEl = document.getElementById("edit-pasted-image-name");
const editErrorEl = document.getElementById("edit-error");
const editSaveBtn = document.getElementById("edit-save-btn");

let editVisibility = true;
let editUploadMode = "file";
let editSelectedFile = null;
let editPastedImageFile = null;

function resetEditUploadForm() {
  editUploadMode = "file";
  editSelectedFile = null;
  editPastedImageFile = null;
  editUploadTabs.querySelectorAll("button").forEach((b) => b.classList.toggle("active", b.dataset.tab === "file"));
  editFilePanel.style.display = "block";
  editLinkPanel.style.display = "none";
  editFileInput.value = "";
  editFilenameEl.textContent = "";
  editLinkInput.value = "";
  editPastedImageNameEl.textContent = "";
  editErrorEl.textContent = "";
}

editPhotoBtn.addEventListener("click", () => {
  if (!currentPhoto) return;
  settingsMenu.classList.remove("open");

  resetEditUploadForm();
  editVisibility = !!currentPhoto.isPublic;
  editVisibilityToggle.querySelectorAll("button").forEach((b) => {
    b.classList.toggle("active", (b.dataset.visibility === "true") === editVisibility);
  });

  editModalOverlay.classList.remove("hidden");
});

editModalOverlay.addEventListener("click", (e) => {
  if (e.target === editModalOverlay) editModalOverlay.classList.add("hidden");
});

editVisibilityToggle.querySelectorAll("button").forEach((btn) => {
  btn.addEventListener("click", () => {
    editVisibilityToggle.querySelectorAll("button").forEach((b) => b.classList.remove("active"));
    btn.classList.add("active");
    editVisibility = btn.dataset.visibility === "true";
  });
});

editUploadTabs.querySelectorAll("button").forEach((btn) => {
  btn.addEventListener("click", () => {
    editUploadTabs.querySelectorAll("button").forEach((b) => b.classList.remove("active"));
    btn.classList.add("active");
    editUploadMode = btn.dataset.tab;
    editFilePanel.style.display = editUploadMode === "file" ? "block" : "none";
    editLinkPanel.style.display = editUploadMode === "link" ? "block" : "none";
    editErrorEl.textContent = "";
  });
});

editUploadDrop.addEventListener("click", () => editFileInput.click());
editFileInput.addEventListener("change", () => {
  editSelectedFile = editFileInput.files[0] || null;
  editFilenameEl.textContent = editSelectedFile ? editSelectedFile.name : "";
});

editLinkInput.addEventListener("paste", (e) => {
  const items = e.clipboardData && e.clipboardData.items;
  if (!items) return;

  for (const item of items) {
    if (item.type && item.type.startsWith("image/")) {
      e.preventDefault();
      const file = item.getAsFile();
      if (file) {
        editPastedImageFile = file;
        editLinkInput.value = "";
        editPastedImageNameEl.textContent = `📎 이미지가 첨부되었습니다 (${file.name || "clipboard-image"})`;
      }
      return;
    }
  }
});

editLinkInput.addEventListener("input", () => {
  if (editPastedImageFile) {
    editPastedImageFile = null;
    editPastedImageNameEl.textContent = "";
  }
});

editSaveBtn.addEventListener("click", async () => {
  if (!currentPhoto) return;
  editErrorEl.textContent = "";

  let body;
  let isForm;

  if (editUploadMode === "file" && editSelectedFile) {
    body = new FormData();
    body.append("file", editSelectedFile);
    body.append("isPublic", editVisibility);
    isForm = true;
  } else if (editPastedImageFile) {
    body = new FormData();
    body.append("file", editPastedImageFile);
    body.append("isPublic", editVisibility);
    isForm = true;
  } else if (editUploadMode === "link" && editLinkInput.value.trim()) {
    body = { imageUrl: editLinkInput.value.trim(), isPublic: editVisibility };
    isForm = false;
  } else {
    // 이미지를 바꾸지 않고 공개 여부만 수정
    body = { isPublic: editVisibility };
    isForm = false;
  }

  editSaveBtn.disabled = true;
  try {
    await apiFetch(`/api/photos/${encodeURIComponent(currentPhoto.photoId)}`, {
      method: "PATCH",
      body,
      isForm,
    });
    editModalOverlay.classList.add("hidden");
    closePhotoModal();
    loadPhotos();
  } catch (err) {
    editErrorEl.textContent = err.message || "수정에 실패했습니다.";
  } finally {
    editSaveBtn.disabled = false;
  }
});
