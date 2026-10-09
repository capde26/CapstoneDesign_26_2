import { requireLogin, logout, getCurrentUserId } from "./auth.js";
import { getCurrentUserName } from "./auth.js";
import { apiFetch } from "./api.js";
import { isMockMode, mockStashUploadedImage } from "./mock.js";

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
const uploadBtn = document.getElementById("upload-btn");
const grid = document.getElementById("photo-grid");
const emptyState = document.getElementById("empty-state");
const userNameEl = document.getElementById("user-name-el");

folderTitleEl.textContent = folderNameFromQuery || "Photo";
if (!isFolderOwner) {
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

// ---------- 사진 목록 ----------
function escapeHtml(str) {
  const div = document.createElement("div");
  div.textContent = str ?? "";
  return div.innerHTML;
}

// 백엔드가 status 필드를 내려주면 READY만 남기고, 아직 없으면(지금 mock) 그대로 다 보여준다.
function filterReadyPhotos(photos) {
  return (photos || []).filter((p) => p.status === undefined || p.status === "READY");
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
      ${photo.visibility === "PRIVATE" ? `<span class="private-badge">비공개</span>` : ""}
      <img src="${escapeHtml(photo.thumbnailUrl || photo.imageUrl)}" alt="" />
    `;
    cell.addEventListener("click", () => openPhotoModal(photo.photoId));
    grid.appendChild(cell);
  });
}

async function loadPhotos() {
  try {
    const data = await apiFetch(`/api/folders/${encodeURIComponent(folderId)}/photos`);
    renderPhotos(filterReadyPhotos(data.photos));
  } catch (err) {
    grid.innerHTML = "";
    emptyState.textContent = err.message || "사진을 불러오지 못했습니다.";
    emptyState.style.display = "block";
  }
}
loadPhotos();

// ---------- 업로드 ----------
const uploadPopover = document.getElementById("upload-popover");
const uploadInputArea = document.getElementById("upload-input-area");
const uploadTabs = document.getElementById("upload-tabs");
const uploadFilePanel = document.getElementById("upload-file-panel");
const uploadLinkPanel = document.getElementById("upload-link-panel");
const uploadDrop = document.getElementById("upload-drop");
const uploadFileInput = document.getElementById("upload-file-input");
const uploadLinkInput = document.getElementById("upload-link-input");
const uploadStaged = document.getElementById("upload-staged");
const uploadStagedThumb = document.getElementById("upload-staged-thumb");
const uploadStagedLabel = document.getElementById("upload-staged-label");
const uploadStagedRemove = document.getElementById("upload-staged-remove");
const uploadErrorEl = document.getElementById("upload-error");
const uploadStatusEl = document.getElementById("upload-status");
const uploadSubmitBtn = document.getElementById("upload-submit-btn");
let uploadVisibility = "MEMBERS";
let uploadMode = "file";
// 한 번에 1장만. 선택된 이미지 하나를 들고 있는다: { kind: "file" | "url", file?, url?, label, thumb }
let staged = null;

const ALLOWED_UPLOAD_TYPES = ["image/jpeg", "image/png"];
const MAX_UPLOAD_SIZE = 10 * 1024 * 1024; // 10MB

function validateImageFile(file) {
  if (!ALLOWED_UPLOAD_TYPES.includes(file.type)) return "JPEG 또는 PNG 이미지만 업로드할 수 있습니다.";
  if (file.size > MAX_UPLOAD_SIZE) return "파일 크기는 10MB 이하여야 합니다.";
  return null;
}

function setUploadStatus(text) {
  uploadStatusEl.textContent = text;
}

function renderStaged() {
  if (staged) {
    uploadInputArea.style.display = "none";
    uploadStaged.style.display = "flex";
    uploadStagedThumb.src = staged.thumb;
    uploadStagedLabel.textContent = staged.label;
  } else {
    uploadInputArea.style.display = "block";
    uploadStaged.style.display = "none";
    uploadStagedThumb.removeAttribute("src");
  }
}

function stageFile(file, label) {
  const invalid = validateImageFile(file);
  if (invalid) {
    uploadErrorEl.textContent = invalid;
    uploadFileInput.value = "";
    return;
  }
  clearStaged();
  staged = { kind: "file", file, label: label || file.name || "image", thumb: URL.createObjectURL(file) };
  uploadErrorEl.textContent = "";
  renderStaged();
}

function stageUrl(url) {
  clearStaged();
  staged = { kind: "url", url, label: url, thumb: url };
  uploadErrorEl.textContent = "";
  renderStaged();
}

function clearStaged() {
  if (staged && staged.kind === "file" && staged.thumb) URL.revokeObjectURL(staged.thumb);
  staged = null;
  uploadFileInput.value = "";
  uploadLinkInput.value = "";
  renderStaged();
}

// presigned URL로 S3에 직접 전송. mock 모드에서는 실제 S3가 없으므로 파일 내용을 저장소에 보관한다.
async function putFileToUrl(uploadUrl, photoId, file) {
  if (isMockMode()) {
    await mockStashUploadedImage(photoId, file);
    return;
  }
  const res = await fetch(uploadUrl, {
    method: "PUT",
    headers: { "Content-Type": file.type },
    body: file,
  });
  if (!res.ok) throw new Error("사진 전송에 실패했습니다.");
}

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
    uploadVisibility = btn.dataset.visibility;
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

uploadStagedRemove.addEventListener("click", clearStaged);

uploadDrop.addEventListener("click", () => uploadFileInput.click());
uploadFileInput.addEventListener("change", () => {
  const file = uploadFileInput.files[0];
  if (file) stageFile(file, file.name);
});

// 이미지 데이터를 붙여넣은 경우(URL 텍스트가 아님)는 파일 선택과 동일하게 처리한다.
uploadLinkInput.addEventListener("paste", (e) => {
  const items = e.clipboardData && e.clipboardData.items;
  if (!items) return;
  for (const item of items) {
    if (item.type && item.type.startsWith("image/")) {
      e.preventDefault();
      const file = item.getAsFile();
      if (file) stageFile(file, file.name || "붙여넣은 이미지");
      return;
    }
  }
});

// URL을 다 입력하고 포커스를 벗어나거나 Enter를 누르면 선택된 것으로 처리한다.
uploadLinkInput.addEventListener("change", () => {
  const url = uploadLinkInput.value.trim();
  if (url) stageUrl(url);
});

function resetUploadForm() {
  clearStaged();
  setUploadStatus("");
}

uploadSubmitBtn.addEventListener("click", async () => {
  uploadErrorEl.textContent = "";
  setUploadStatus("");

  // 아직 반영 안 된(blur 전) URL 입력이 있으면 선택 처리한다.
  if (!staged && uploadMode === "link" && uploadLinkInput.value.trim()) {
    stageUrl(uploadLinkInput.value.trim());
  }
  if (!staged) {
    uploadErrorEl.textContent = "업로드할 파일을 선택하거나 이미지 URL을 입력해주세요.";
    return;
  }

  uploadSubmitBtn.disabled = true;
  try {
    if (staged.kind === "url") {
      setUploadStatus("업로드 중...");
      await apiFetch(`/api/folders/${encodeURIComponent(folderId)}/photos/url`, {
        method: "POST",
        body: { imageUrl: staged.url, visibility: uploadVisibility },
      });
    } else {
      const file = staged.file;
      // 1) 업로드 URL 발급
      setUploadStatus("업로드 준비 중...");
      const prep = await apiFetch(`/api/folders/${encodeURIComponent(folderId)}/photos/prepare`, {
        method: "POST",
        body: {
          visibility: uploadVisibility,
          contentType: file.type,
          size: file.size,
          fileName: file.name || "image",
        },
      });
      // 2) Presigned URL로 S3에 직접 전송
      setUploadStatus("사진 전송 중...");
      await putFileToUrl(prep.uploadUrl, prep.photoId, file);
      // 3) 완료 API 호출(백엔드가 S3 객체·형식·크기 검증 후 READY 처리)
      setUploadStatus("완료 처리 중...");
      await apiFetch(`/api/photos/${encodeURIComponent(prep.photoId)}/complete`, { method: "POST", body: {} });
    }
    uploadPopover.classList.add("hidden");
    resetUploadForm();
    loadPhotos();
  } catch (err) {
    // 실패 시 선택한 파일/입력을 유지해 바로 다시 시도할 수 있게 한다.
    setUploadStatus("");
    uploadErrorEl.textContent = (err.message || "업로드에 실패했습니다.") + " 다시 시도해주세요.";
  } finally {
    uploadSubmitBtn.disabled = false;
  }
});

// ---------- 사진 확장 모달 ----------
const photoModalOverlay = document.getElementById("photo-modal-overlay");
const photoModalImg = document.getElementById("photo-modal-img");
const photoModalBroken = document.getElementById("photo-modal-broken");
const photoModalVisibility = document.getElementById("photo-modal-visibility");
const photoModalClose = document.getElementById("photo-modal-close");
const settingsWrap = document.getElementById("settings-wrap");
const settingsBtn = document.getElementById("settings-btn");
const settingsMenu = document.getElementById("settings-menu");
const downloadPhotoBtn = document.getElementById("download-photo-btn");
const editPhotoBtn = document.getElementById("edit-photo-btn");
const deletePhotoBtn = document.getElementById("delete-photo-btn");

let currentPhoto = null;
let imgRetried = false;

// 화면 표시는 상세 API의 imageUrl, 다운로드 버튼만 download-url을 쓴다(백엔드 분리 제공).
async function fetchDownloadUrl(photoId) {
  const data = await apiFetch(`/api/photos/${encodeURIComponent(photoId)}/download-url`);
  return data.downloadUrl;
}

async function openPhotoModal(photoId) {
  try {
    const photo = await apiFetch(`/api/photos/${encodeURIComponent(photoId)}`);
    currentPhoto = photo;
    imgRetried = false;

    photoModalVisibility.textContent = photo.visibility === "MEMBERS" ? "공개" : "비공개";

    // 다운로드는 내 사진·남의 공개 사진 모두 가능. 수정/삭제는 소유자만.
    const isOwner = currentUserId && photo.uploaderId === currentUserId;
    downloadPhotoBtn.style.display = "block";
    editPhotoBtn.style.display = isOwner ? "block" : "none";
    deletePhotoBtn.style.display = isOwner ? "block" : "none";
    settingsMenu.classList.remove("open");

    // 이미지 표시 상태 초기화(깨진 이미지 안내 숨김, 공개 뱃지 복원)
    photoModalBroken.style.display = "none";
    photoModalImg.style.display = "block";
    photoModalVisibility.style.display = "";
    photoModalImg.src = photo.imageUrl;
    photoModalImg.alt = photo.title || "";

    photoModalOverlay.classList.remove("hidden");
  } catch (err) {
    const msg =
      err.status === 403
        ? "접근 권한이 없는 사진입니다."
        : err.status === 404
        ? "사진을 찾을 수 없습니다."
        : err.message || "사진을 불러오지 못했습니다.";
    alert(msg);
  }
}

// 이미지 로딩 실패 시: 먼저 상세를 다시 받아 새 URL로 재시도(만료 대응),
// 그래도 실패하면(URL이 이미지가 아니거나 깨진 경우) 안내를 띄워 삭제는 가능하게 한다.
photoModalImg.addEventListener("error", async () => {
  if (!currentPhoto) return;
  const failedSrc = photoModalImg.getAttribute("src");
  if (!imgRetried) {
    imgRetried = true;
    try {
      const fresh = await apiFetch(`/api/photos/${encodeURIComponent(currentPhoto.photoId)}`);
      currentPhoto = fresh;
      // URL이 바뀐 경우(만료→재발급)만 다시 시도한다. 같은 URL이면 삭제 안내로 넘어간다.
      if (fresh.imageUrl && fresh.imageUrl !== failedSrc) {
        photoModalImg.src = fresh.imageUrl;
        return;
      }
    } catch (e) {
      // 아래에서 깨진 이미지 안내로 넘어간다.
    }
  }
  // 깨진 이미지: 공개 뱃지와 다운로드는 의미가 없으므로 숨긴다(수정·삭제는 유지).
  photoModalImg.style.display = "none";
  photoModalBroken.style.display = "flex";
  photoModalVisibility.style.display = "none";
  downloadPhotoBtn.style.display = "none";
});

function closePhotoModal() {
  photoModalOverlay.classList.add("hidden");
  currentPhoto = null;
}

// 브라우저 기본 confirm 대신 쓰는 확인 모달(주소 "localhost:5500 내용" 문구가 안 뜬다).
const confirmModal = document.getElementById("confirm-modal-overlay");
const confirmMessage = document.getElementById("confirm-message");
const confirmOkBtn = document.getElementById("confirm-ok-btn");
const confirmCancelBtn = document.getElementById("confirm-cancel-btn");

function confirmDialog(message) {
  return new Promise((resolve) => {
    confirmMessage.textContent = message;
    confirmModal.classList.remove("hidden");
    const close = (result) => {
      confirmModal.classList.add("hidden");
      confirmOkBtn.removeEventListener("click", onOk);
      confirmCancelBtn.removeEventListener("click", onCancel);
      confirmModal.removeEventListener("click", onOverlay);
      resolve(result);
    };
    const onOk = () => close(true);
    const onCancel = () => close(false);
    const onOverlay = (e) => {
      if (e.target === confirmModal) close(false);
    };
    confirmOkBtn.addEventListener("click", onOk);
    confirmCancelBtn.addEventListener("click", onCancel);
    confirmModal.addEventListener("click", onOverlay);
  });
}

photoModalClose.addEventListener("click", closePhotoModal);
photoModalOverlay.addEventListener("click", (e) => {
  if (e.target === photoModalOverlay) closePhotoModal();
});

settingsBtn.addEventListener("click", (e) => {
  e.stopPropagation();
  settingsMenu.classList.toggle("open");
});

downloadPhotoBtn.addEventListener("click", async () => {
  if (!currentPhoto) return;
  settingsMenu.classList.remove("open");
  try {
    const url = await fetchDownloadUrl(currentPhoto.photoId);
    const a = document.createElement("a");
    a.href = url;
    a.download = "";
    document.body.appendChild(a);
    a.click();
    a.remove();
  } catch (err) {
    alert(err.message || "다운로드에 실패했습니다.");
  }
});
document.addEventListener("click", (e) => {
  if (!settingsWrap.contains(e.target)) settingsMenu.classList.remove("open");
});

deletePhotoBtn.addEventListener("click", async () => {
  if (!currentPhoto) return;
  settingsMenu.classList.remove("open");
  const photoId = currentPhoto.photoId;
  const ok = await confirmDialog("이 사진을 삭제하시겠습니까?");
  if (!ok) return;

  try {
    await apiFetch(`/api/photos/${encodeURIComponent(photoId)}`, { method: "DELETE" });
    closePhotoModal();
    loadPhotos();
  } catch (err) {
    alert(err.message || "삭제에 실패했습니다.");
  }
});

// ---------- 사진 수정 모달 (현재 사진을 카드로 보여주고, X로 지워야 교체 입력이 뜬다) ----------
const editModalOverlay = document.getElementById("edit-modal-overlay");
const editVisibilityToggle = document.getElementById("edit-visibility-toggle");
const editInputArea = document.getElementById("edit-input-area");
const editUploadTabs = document.getElementById("edit-upload-tabs");
const editFilePanel = document.getElementById("edit-file-panel");
const editLinkPanel = document.getElementById("edit-link-panel");
const editUploadDrop = document.getElementById("edit-upload-drop");
const editFileInput = document.getElementById("edit-file-input");
const editLinkInput = document.getElementById("edit-link-input");
const editStaged = document.getElementById("edit-staged");
const editStagedThumb = document.getElementById("edit-staged-thumb");
const editStagedLabel = document.getElementById("edit-staged-label");
const editStagedRemove = document.getElementById("edit-staged-remove");
const editErrorEl = document.getElementById("edit-error");
const editSaveBtn = document.getElementById("edit-save-btn");

let editVisibility = "MEMBERS";
let editUploadMode = "file";
// 교체 이미지 상태. kind: "existing"(현재 사진 유지) | "file" | "url". null이면 교체 입력이 보인다.
let editStagedState = null;

function renderEditStaged() {
  if (editStagedState) {
    editInputArea.style.display = "none";
    editStaged.style.display = "flex";
    editStagedThumb.src = editStagedState.thumb;
    editStagedLabel.textContent = editStagedState.label;
  } else {
    editInputArea.style.display = "block";
    editStaged.style.display = "none";
    editStagedThumb.removeAttribute("src");
  }
}

function revokeEditThumb() {
  if (editStagedState && editStagedState.kind === "file" && editStagedState.thumb) {
    URL.revokeObjectURL(editStagedState.thumb);
  }
}

function stageEditExisting() {
  revokeEditThumb();
  editStagedState = { kind: "existing", label: currentPhoto.title || "현재 사진", thumb: currentPhoto.imageUrl };
  renderEditStaged();
}

function stageEditFile(file, label) {
  const invalid = validateImageFile(file);
  if (invalid) {
    editErrorEl.textContent = invalid;
    editFileInput.value = "";
    return;
  }
  revokeEditThumb();
  editStagedState = { kind: "file", file, label: label || file.name || "image", thumb: URL.createObjectURL(file) };
  editErrorEl.textContent = "";
  renderEditStaged();
}

function stageEditUrl(url) {
  revokeEditThumb();
  editStagedState = { kind: "url", url, label: url, thumb: url };
  editErrorEl.textContent = "";
  renderEditStaged();
}

function clearEditStaged() {
  revokeEditThumb();
  editStagedState = null;
  editFileInput.value = "";
  editLinkInput.value = "";
  renderEditStaged();
}

editPhotoBtn.addEventListener("click", () => {
  if (!currentPhoto) return;
  settingsMenu.classList.remove("open");

  // 교체 입력 초기화(파일 탭 기본)
  editUploadMode = "file";
  editUploadTabs.querySelectorAll("button").forEach((b) => b.classList.toggle("active", b.dataset.tab === "file"));
  editFilePanel.style.display = "block";
  editLinkPanel.style.display = "none";
  editFileInput.value = "";
  editLinkInput.value = "";
  editErrorEl.textContent = "";

  // 공개 범위를 현재 값으로 세팅
  editVisibility = currentPhoto.visibility;
  editVisibilityToggle.querySelectorAll("button").forEach((b) => {
    b.classList.toggle("active", b.dataset.visibility === editVisibility);
  });

  // 현재 사진을 카드로 표시(교체 입력은 숨김)
  stageEditExisting();

  editModalOverlay.classList.remove("hidden");
});

editModalOverlay.addEventListener("click", (e) => {
  if (e.target === editModalOverlay) editModalOverlay.classList.add("hidden");
});

editVisibilityToggle.querySelectorAll("button").forEach((btn) => {
  btn.addEventListener("click", () => {
    editVisibilityToggle.querySelectorAll("button").forEach((b) => b.classList.remove("active"));
    btn.classList.add("active");
    editVisibility = btn.dataset.visibility;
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

editStagedRemove.addEventListener("click", clearEditStaged);

editUploadDrop.addEventListener("click", () => editFileInput.click());
editFileInput.addEventListener("change", () => {
  const file = editFileInput.files[0];
  if (file) stageEditFile(file, file.name);
});

editLinkInput.addEventListener("paste", (e) => {
  const items = e.clipboardData && e.clipboardData.items;
  if (!items) return;
  for (const item of items) {
    if (item.type && item.type.startsWith("image/")) {
      e.preventDefault();
      const file = item.getAsFile();
      if (file) stageEditFile(file, file.name || "붙여넣은 이미지");
      return;
    }
  }
});

editLinkInput.addEventListener("change", () => {
  const url = editLinkInput.value.trim();
  if (url) stageEditUrl(url);
});

// 이미지 파일 교체: 업로드와 동일한 presigned 3단계(발급 → S3 전송 → 완료).
async function replacePhotoFile(photoId, file) {
  const prep = await apiFetch(`/api/photos/${encodeURIComponent(photoId)}/replace/prepare`, {
    method: "POST",
    body: { contentType: file.type, size: file.size, fileName: file.name || "image" },
  });
  await putFileToUrl(prep.uploadUrl, photoId, file);
  await apiFetch(`/api/photos/${encodeURIComponent(photoId)}/replace/complete`, { method: "POST", body: {} });
}

editSaveBtn.addEventListener("click", async () => {
  if (!currentPhoto) return;
  editErrorEl.textContent = "";

  // 아직 반영 안 된(blur 전) URL 입력이 있으면 교체로 처리한다.
  if (!editStagedState && editUploadMode === "link" && editLinkInput.value.trim()) {
    stageEditUrl(editLinkInput.value.trim());
  }

  const photoId = currentPhoto.photoId;
  const visibilityChanged = editVisibility !== currentPhoto.visibility;
  const replacingFile = editStagedState && editStagedState.kind === "file";
  const replacingUrl = editStagedState && editStagedState.kind === "url";

  editSaveBtn.disabled = true;
  try {
    // 이미지 교체(선택 시) + 공개 범위 변경(바뀐 경우)
    if (replacingFile) {
      await replacePhotoFile(photoId, editStagedState.file);
    } else if (replacingUrl) {
      await apiFetch(`/api/photos/${encodeURIComponent(photoId)}/replace-url`, {
        method: "POST",
        body: { imageUrl: editStagedState.url },
      });
    }
    if (visibilityChanged) {
      await apiFetch(`/api/photos/${encodeURIComponent(photoId)}`, {
        method: "PATCH",
        body: { visibility: editVisibility },
      });
    }
    editModalOverlay.classList.add("hidden");
    closePhotoModal();
    loadPhotos();
  } catch (err) {
    editErrorEl.textContent = err.message || "수정에 실패했습니다.";
  } finally {
    editSaveBtn.disabled = false;
  }
});
