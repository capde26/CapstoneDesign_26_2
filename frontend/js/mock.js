// 개발용 목업 데이터. 백엔드(폴더/사진 API)가 준비되기 전까지 쓰는 임시 응답이다.
// 로그인/로그아웃은 이제 Cognito가 직접 처리하므로 여기서 흉내내지 않는다 (auth.js 참고).
// 페이지를 이동해도 만든 폴더/사진이 사라지지 않도록 localStorage에 저장해둔다.

export const MOCK_USER = {
  userId: "mock-user-1",
  loginId: "tester",
  name: "테스트유저",
  studentId: "2026000000",
  email: "tester@khu.ac.kr",
  phoneNumber: "010-0000-0000",
  role: "USER",
  status: "ACTIVE",
};

const MOCK_STORAGE_KEY = "mockGalleryData.v2";

const DEFAULT_MOCK_FOLDERS = [
  {
    folderId: "mock-user-1",
    folderName: "테스트유저",
    ownerId: "mock-user-1",
    ownerName: "테스트유저",
    thumbnailUrl: "https://picsum.photos/seed/f1/400/300",
  },
  {
    folderId: "other-user",
    folderName: "다른유저",
    ownerId: "other-user",
    ownerName: "다른유저",
    thumbnailUrl: "https://picsum.photos/seed/f2/400/300",
  },
];

const DEFAULT_MOCK_PHOTOS = {
  "mock-user-1": [
    { photoId: "p1", folderId: "mock-user-1", imageUrl: "https://picsum.photos/seed/p1/800/600", thumbnailUrl: "https://picsum.photos/seed/p1/400/300", title: "첫 사진", visibility: "MEMBERS", status: "READY", uploaderId: "mock-user-1", createdAt: "2026-05-16", updatedAt: "2026-05-16" },
    { photoId: "p2", folderId: "mock-user-1", imageUrl: "https://picsum.photos/seed/p2/800/600", thumbnailUrl: "https://picsum.photos/seed/p2/400/300", title: "둘째 사진(비공개)", visibility: "PRIVATE", status: "READY", uploaderId: "mock-user-1", createdAt: "2026-05-16", updatedAt: "2026-05-16" },
    { photoId: "p3", folderId: "mock-user-1", imageUrl: "https://picsum.photos/seed/p3/800/600", thumbnailUrl: "https://picsum.photos/seed/p3/400/300", title: "셋째 사진", visibility: "MEMBERS", status: "READY", uploaderId: "mock-user-1", createdAt: "2026-05-16", updatedAt: "2026-05-16" },
  ],
  "other-user": [
    { photoId: "p4", folderId: "other-user", imageUrl: "https://picsum.photos/seed/p4/800/600", thumbnailUrl: "https://picsum.photos/seed/p4/400/300", title: "공개 사진", visibility: "MEMBERS", status: "READY", uploaderId: "other-user", createdAt: "2026-05-10", updatedAt: "2026-05-10" },
    { photoId: "p5", folderId: "other-user", imageUrl: "https://picsum.photos/seed/p5/800/600", thumbnailUrl: "https://picsum.photos/seed/p5/400/300", title: "비공개 사진", visibility: "PRIVATE", status: "READY", uploaderId: "other-user", createdAt: "2026-05-10", updatedAt: "2026-05-10" },
  ],
};

function loadMockState() {
  try {
    const raw = localStorage.getItem(MOCK_STORAGE_KEY);
    if (raw) return JSON.parse(raw);
  } catch (e) {
    // 파싱 실패 시 기본값으로 대체
  }
  return null;
}

const savedMockState = loadMockState();
const mockFolders = savedMockState ? savedMockState.folders : structuredCloneMock(DEFAULT_MOCK_FOLDERS);
const mockPhotos = savedMockState ? savedMockState.photos : structuredCloneMock(DEFAULT_MOCK_PHOTOS);

function structuredCloneMock(value) {
  return JSON.parse(JSON.stringify(value));
}

function saveMockState() {
  try {
    localStorage.setItem(MOCK_STORAGE_KEY, JSON.stringify({ folders: mockFolders, photos: mockPhotos }));
  } catch (e) {
    // 저장 실패는 무시 (예: 프라이빗 모드)
  }
}

function mockDelay(data) {
  return new Promise((resolve) => setTimeout(() => resolve(data), 200));
}

function fileToDataUrl(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result);
    reader.onerror = () => reject(new Error("이미지를 읽는 데 실패했습니다."));
    reader.readAsDataURL(file);
  });
}

// 폴더 목록에 보이는 대표 이미지 = 그 폴더의 가장 최근 "공개" 사진
function refreshFolderThumbnail(folderId) {
  const folder = mockFolders.find((f) => f.folderId === folderId);
  if (!folder) return;
  const list = mockPhotos[folderId] || [];
  const latestPublic = list.find((p) => p.visibility === "MEMBERS");
  folder.thumbnailUrl = latestPublic ? latestPublic.thumbnailUrl : "";
}

function findMockPhoto(photoId) {
  for (const fid in mockPhotos) {
    const found = mockPhotos[fid].find((p) => p.photoId === photoId);
    if (found) return found;
  }
  return null;
}

function mockError(message, status) {
  const err = new Error(message);
  err.status = status;
  return err;
}

export function isMockMode() {
  if (!import.meta.env.DEV) return false;
  try {
    return localStorage.getItem("mockMode") === "1";
  } catch (e) {
    return false;
  }
}

export async function mockApiFetch(path, { method = "GET", body, isForm } = {}) {
  const currentUserId = MOCK_USER.userId;
  const [pathname, query] = path.split("?");
  const searchParams = new URLSearchParams(query || "");

  if (pathname === "/api/auth/me" && method === "GET") {
    return mockDelay({ ...MOCK_USER });
  }

  if (pathname === "/api/folders" && method === "GET") {
    mockFolders.forEach((f) => refreshFolderThumbnail(f.folderId));
    return mockDelay({ folders: mockFolders });
  }
  let m = pathname.match(/^\/api\/folders\/([^/]+)\/photos$/);
  if (m && method === "GET") {
    const folderId = m[1];
    const folder = mockFolders.find((f) => f.folderId === folderId);
    if (!folder) throw mockError("폴더를 찾을 수 없습니다.", 404);
    let list = mockPhotos[folderId] || [];
    if (folder.ownerId !== currentUserId) list = list.filter((p) => p.visibility === "MEMBERS");
    return mockDelay({ photos: list });
  }
  if (m && method === "POST") {
    const folderId = m[1];
    const folder = mockFolders.find((f) => f.folderId === folderId);
    if (!folder) throw mockError("폴더를 찾을 수 없습니다.", 404);
    if (folder.ownerId !== currentUserId) throw mockError("본인 폴더에만 업로드할 수 있습니다.", 403);

    const payload = isForm ? Object.fromEntries(body.entries()) : body;
    const seed = Date.now();
    // 링크면 그 URL을 그대로 쓰고, 파일/붙여넣은 이미지면 실제 내용을 읽어서 보여준다.
    let imageUrl = payload.imageUrl;
    if (!imageUrl && payload.file instanceof File) {
      imageUrl = await fileToDataUrl(payload.file);
    }
    if (!imageUrl) {
      imageUrl = `https://picsum.photos/seed/${seed}/800/600`;
    }

    const newPhoto = {
      photoId: "p" + seed,
      folderId,
      imageUrl,
      thumbnailUrl: imageUrl,
      title: payload.title || "",
      visibility: payload.visibility === "PRIVATE" ? "PRIVATE" : "MEMBERS",
      status: "READY",
      uploaderId: currentUserId,
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    };
    mockPhotos[folderId] = mockPhotos[folderId] || [];
    mockPhotos[folderId].unshift(newPhoto);
    refreshFolderThumbnail(folderId);
    saveMockState();
    return mockDelay({ photoId: newPhoto.photoId, imageUrl: newPhoto.imageUrl });
  }

  // 업로드 준비: 사진 레코드를 PENDING으로 만들고 presigned 업로드 URL을 발급한 것처럼 응답한다.
  m = pathname.match(/^\/api\/folders\/([^/]+)\/photos\/prepare$/);
  if (m && method === "POST") {
    const folderId = m[1];
    const folder = mockFolders.find((f) => f.folderId === folderId);
    if (!folder) throw mockError("폴더를 찾을 수 없습니다.", 404);
    if (folder.ownerId !== currentUserId) throw mockError("본인 폴더에만 업로드할 수 있습니다.", 403);
    const payload = body || {};
    const photoId = "p" + Date.now();
    mockPhotos[folderId] = mockPhotos[folderId] || [];
    mockPhotos[folderId].unshift({
      photoId,
      folderId,
      imageUrl: "",
      thumbnailUrl: "",
      title: payload.title || "",
      visibility: payload.visibility === "PRIVATE" ? "PRIVATE" : "MEMBERS",
      status: "PENDING",
      uploaderId: currentUserId,
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    });
    saveMockState();
    return mockDelay({ photoId, uploadUrl: "mock://put/" + photoId });
  }

  // 업로드 완료: PENDING 사진을 READY로 바꾼다. 이미지가 없으면(파일 내용 미보관) 플레이스홀더를 넣는다.
  m = pathname.match(/^\/api\/photos\/([^/]+)\/complete$/);
  if (m && method === "POST") {
    const photo = findMockPhoto(m[1]);
    if (!photo) throw mockError("사진을 찾을 수 없습니다.", 404);
    if (photo.uploaderId !== currentUserId) throw mockError("본인 사진만 완료할 수 있습니다.", 403);
    if (photo.status === "READY") throw mockError("이미 완료된 사진입니다.", 409);
    if (!photo.imageUrl) {
      photo.imageUrl = `https://picsum.photos/seed/${photo.photoId}/800/600`;
      photo.thumbnailUrl = photo.imageUrl;
    }
    photo.status = "READY";
    photo.updatedAt = new Date().toISOString();
    refreshFolderThumbnail(photo.folderId);
    saveMockState();
    return mockDelay({ photoId: photo.photoId, status: "READY" });
  }

  // URL 이미지 업로드: 한 번에 READY 상태로 생성한다.
  m = pathname.match(/^\/api\/folders\/([^/]+)\/photos\/url$/);
  if (m && method === "POST") {
    const folderId = m[1];
    const folder = mockFolders.find((f) => f.folderId === folderId);
    if (!folder) throw mockError("폴더를 찾을 수 없습니다.", 404);
    if (folder.ownerId !== currentUserId) throw mockError("본인 폴더에만 업로드할 수 있습니다.", 403);
    const payload = body || {};
    if (!payload.imageUrl) throw mockError("이미지 URL이 필요합니다.", 400);
    const photoId = "p" + Date.now();
    mockPhotos[folderId] = mockPhotos[folderId] || [];
    mockPhotos[folderId].unshift({
      photoId,
      folderId,
      imageUrl: payload.imageUrl,
      thumbnailUrl: payload.imageUrl,
      title: payload.title || "",
      visibility: payload.visibility === "PRIVATE" ? "PRIVATE" : "MEMBERS",
      status: "READY",
      uploaderId: currentUserId,
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    });
    refreshFolderThumbnail(folderId);
    saveMockState();
    return mockDelay({ photoId, status: "READY" });
  }

  // 사진 파일 교체 준비 (presigned 업로드 URL 발급처럼 응답)
  m = pathname.match(/^\/api\/photos\/([^/]+)\/replace\/prepare$/);
  if (m && method === "POST") {
    const photo = findMockPhoto(m[1]);
    if (!photo) throw mockError("사진을 찾을 수 없습니다.", 404);
    if (photo.uploaderId !== currentUserId) throw mockError("본인 사진만 교체할 수 있습니다.", 403);
    return mockDelay({ photoId: photo.photoId, uploadUrl: "mock://put/" + photo.photoId });
  }

  // 사진 파일 교체 완료 (이미지는 S3 PUT 단계에서 이미 교체됨)
  m = pathname.match(/^\/api\/photos\/([^/]+)\/replace\/complete$/);
  if (m && method === "POST") {
    const photo = findMockPhoto(m[1]);
    if (!photo) throw mockError("사진을 찾을 수 없습니다.", 404);
    if (photo.uploaderId !== currentUserId) throw mockError("본인 사진만 교체할 수 있습니다.", 403);
    photo.updatedAt = new Date().toISOString();
    refreshFolderThumbnail(photo.folderId);
    saveMockState();
    return mockDelay({ photoId: photo.photoId });
  }

  // URL 이미지 교체 (한 번에 처리)
  m = pathname.match(/^\/api\/photos\/([^/]+)\/replace-url$/);
  if (m && method === "POST") {
    const photo = findMockPhoto(m[1]);
    if (!photo) throw mockError("사진을 찾을 수 없습니다.", 404);
    if (photo.uploaderId !== currentUserId) throw mockError("본인 사진만 교체할 수 있습니다.", 403);
    const payload = body || {};
    if (!payload.imageUrl) throw mockError("이미지 URL이 필요합니다.", 400);
    photo.imageUrl = payload.imageUrl;
    photo.thumbnailUrl = payload.imageUrl;
    photo.updatedAt = new Date().toISOString();
    refreshFolderThumbnail(photo.folderId);
    saveMockState();
    return mockDelay({ photoId: photo.photoId });
  }

  m = pathname.match(/^\/api\/photos\/([^/]+)\/download-url$/);
  if (m && method === "GET") {
    const photo = findMockPhoto(m[1]);
    if (!photo) throw mockError("사진을 찾을 수 없습니다.", 404);
    if (photo.visibility !== "MEMBERS" && photo.uploaderId !== currentUserId) throw mockError("비공개 사진입니다.", 403);
    return mockDelay({ downloadUrl: photo.imageUrl });
  }

  m = pathname.match(/^\/api\/photos\/([^/]+)$/);
  if (m && method === "GET") {
    const photo = findMockPhoto(m[1]);
    if (!photo) throw mockError("사진을 찾을 수 없습니다.", 404);
    if (photo.visibility !== "MEMBERS" && photo.uploaderId !== currentUserId) throw mockError("비공개 사진입니다.", 403);
    return mockDelay(photo);
  }
  if (m && method === "PATCH") {
    const photo = findMockPhoto(m[1]);
    if (!photo) throw mockError("사진을 찾을 수 없습니다.", 404);
    if (photo.uploaderId !== currentUserId) throw mockError("본인 사진만 수정할 수 있습니다.", 403);
    const payload = isForm ? Object.fromEntries(body.entries()) : body;
    if (payload.title !== undefined) photo.title = payload.title;
    if (payload.visibility !== undefined) photo.visibility = payload.visibility === "PRIVATE" ? "PRIVATE" : "MEMBERS";
    if (payload.imageUrl) {
      photo.imageUrl = payload.imageUrl;
      photo.thumbnailUrl = payload.imageUrl;
    } else if (payload.file instanceof File && payload.file.size > 0) {
      const dataUrl = await fileToDataUrl(payload.file);
      photo.imageUrl = dataUrl;
      photo.thumbnailUrl = dataUrl;
    }
    photo.updatedAt = new Date().toISOString();
    refreshFolderThumbnail(photo.folderId);
    saveMockState();
    return mockDelay(photo);
  }
  if (m && method === "DELETE") {
    const photo = findMockPhoto(m[1]);
    if (!photo) throw mockError("사진을 찾을 수 없습니다.", 404);
    if (photo.uploaderId !== currentUserId) throw mockError("본인 사진만 삭제할 수 있습니다.", 403);
    mockPhotos[photo.folderId] = mockPhotos[photo.folderId].filter((p) => p.photoId !== photo.photoId);
    refreshFolderThumbnail(photo.folderId);
    saveMockState();
    return mockDelay({ message: "삭제되었습니다." });
  }

  throw mockError(`[MOCK] 처리되지 않은 요청: ${method} ${pathname}`, 501);
}

// 실제 S3 PUT 대신, 업로드한 파일 내용을 해당 사진에 보관해 미리보기·목록에 보이게 한다.
export async function mockStashUploadedImage(photoId, file) {
  const dataUrl = await fileToDataUrl(file);
  const photo = findMockPhoto(photoId);
  if (photo) {
    photo.imageUrl = dataUrl;
    photo.thumbnailUrl = dataUrl;
    saveMockState();
  }
}
