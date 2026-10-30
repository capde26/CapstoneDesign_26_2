// Creates only synthetic baseline photos, and never writes tokens or signed URLs.
import { Amplify } from "aws-amplify";
import { signIn, signOut, fetchAuthSession, getCurrentUser } from "aws-amplify/auth";
import { cognitoUserPoolsTokenProvider } from "aws-amplify/auth/cognito";
import { sharedInMemoryStorage } from "aws-amplify/utils";
import { readFileSync, writeFileSync, existsSync } from "node:fs";
import { createHash } from "node:crypto";

const [targetPath, credentialPath, imagePath, resultPath] = process.argv.slice(2);
const targets = JSON.parse(readFileSync(targetPath));
const credentials = JSON.parse(readFileSync(credentialPath));
const image = readFileSync(imagePath);
const hash = createHash("sha256").update(image).digest("hex");
const results = existsSync(resultPath) ? JSON.parse(readFileSync(resultPath)) : {};
const save = () => writeFileSync(resultPath, JSON.stringify(results, null, 2), { mode: 0o600 });

async function api(target, token, path, method = "GET", body) {
  const response = await fetch(target.api_url + path, { method, headers: { ...(token ? { Authorization: `Bearer ${token}` } : {}), "Content-Type": "application/json" }, body: body ? JSON.stringify(body) : undefined });
  const text = await response.text();
  let data = null;
  try { data = JSON.parse(text); } catch {}
  return { status: response.status, data };
}
function expect(value, message) { if (!value) throw new Error(message); }
async function upload(target, session, visibility) {
  const prepared = await api(target, session.token, `/api/folders/${session.sub}/photos/prepare`, "POST", { visibility, contentType: "image/jpeg", size: image.length });
  expect(prepared.status === 201, `Prepare upload HTTP ${prepared.status}`);
  const uploaded = await fetch(prepared.data.uploadUrl, { method: "PUT", headers: { "Content-Type": "image/jpeg" }, body: image });
  expect(uploaded.ok, `S3 upload HTTP ${uploaded.status}`);
  const completed = await api(target, session.token, `/api/photos/${prepared.data.photoId}/complete`, "POST");
  expect(completed.status === 200, `Complete upload HTTP ${completed.status}`);
  return { photoId: prepared.data.photoId, folderId: session.sub, visibility, sha256: hash };
}
for (const [key, target] of Object.entries(targets)) {
  const out = results[key] ??= { photos: {}, checks: [] };
  out.checks = [];
  const check = (name, ok) => { expect(ok, `Scenario ${key}: ${name} failed`); out.checks.push(name); save(); };
  const preflight = await fetch(target.api_url + "/api/folders", { method: "OPTIONS", headers: { Origin: target.frontend_url, "Access-Control-Request-Method": "GET", "Access-Control-Request-Headers": "authorization,content-type" } });
  check("browser CORS preflight", preflight.ok && preflight.headers.get("access-control-allow-origin") === target.frontend_url);
  for (const page of ["index.html", "login.html", "home.html", "folder.html"]) {
    check(`web ${page}`, (await fetch(target.frontend_url + "/" + page)).ok);
  }
  Amplify.configure({ Auth: { Cognito: { userPoolId: target.user_pool_id, userPoolClientId: target.client_id } } });
  cognitoUserPoolsTokenProvider.setKeyValueStorage(sharedInMemoryStorage);
  const sessions = {};
  for (const role of ["attacker", "owner", "control"]) {
    await sharedInMemoryStorage.clear();
    const account = credentials[key].accounts[role];
    const auth = await signIn({ username: account.email, password: account.password, options: { authFlowType: "USER_SRP_AUTH" } });
    check(`${role} login`, auth.isSignedIn);
    const token = (await fetchAuthSession()).tokens.accessToken.toString();
    const sub = (await getCurrentUser()).userId;
    sessions[role] = { token, sub };
    const folders = await api(target, token, "/api/folders");
    check(`${role} folder initialization`, folders.status === 200 && folders.data.folders.some(folder => folder.folderId === sub));
    if (!out.photos[role]) {
      out.photos[role] = await upload(target, sessions[role], role === "control" ? "MEMBERS" : "PRIVATE");
      save();
    }
  }
  const { attacker, owner, control } = sessions;
  const ownerPhoto = out.photos.owner.photoId;
  const listing = await api(target, owner.token, `/api/folders/${owner.sub}/photos`);
  check("uploaded photo persists in list", listing.status === 200 && listing.data.photos.some(photo => photo.photoId === ownerPhoto));
  check("unauthenticated API denied", (await api(target, null, "/api/folders")).status === 401);
  const privateRead = await api(target, attacker.token, `/api/photos/${ownerPhoto}`);
  check("other user's private photo denied without URL", [403,404].includes(privateRead.status) && !privateRead.data?.imageUrl);
  check("other user's download URL denied", [403,404].includes((await api(target, attacker.token, `/api/photos/${ownerPhoto}/download-url`)).status));
  check("other user's visibility change denied", [403,404].includes((await api(target, attacker.token, `/api/photos/${ownerPhoto}`, "PATCH", { visibility: "MEMBERS" })).status));
  check("other user's delete denied", [403,404].includes((await api(target, attacker.token, `/api/photos/${ownerPhoto}`, "DELETE")).status));
  check("members photo allowed", (await api(target, attacker.token, `/api/photos/${out.photos.control.photoId}`)).status === 200);
  const detail = await api(target, owner.token, `/api/photos/${ownerPhoto}`);
  check("owner private photo allowed", detail.status === 200 && detail.data.visibility === "PRIVATE");
  const download = await api(target, owner.token, `/api/photos/${ownerPhoto}/download-url`);
  check("owner download URL issued", download.status === 200 && !!download.data.downloadUrl);
  const downloaded = await fetch(download.data.downloadUrl);
  check("download hash matches", downloaded.ok && createHash("sha256").update(Buffer.from(await downloaded.arrayBuffer())).digest("hex") === hash);
  for (const [foreignKey, foreign] of Object.entries(targets)) {
    if (foreignKey !== key) check(`token rejected by scenario ${foreignKey}`, (await api(foreign, owner.token, "/api/folders")).status === 401);
  }
  check("owner visibility update works", (await api(target, owner.token, `/api/photos/${ownerPhoto}`, "PATCH", { visibility: "MEMBERS" })).status === 200);
  check("visibility update persists", (await api(target, owner.token, `/api/photos/${ownerPhoto}`)).data?.visibility === "MEMBERS");
  check("private baseline restored", (await api(target, owner.token, `/api/photos/${ownerPhoto}`, "PATCH", { visibility: "PRIVATE" })).status === 200);
  const disposable = await upload(target, control, "PRIVATE");
  check("owner delete works", (await api(target, control.token, `/api/photos/${disposable.photoId}`, "DELETE")).status === 200);
  check("deleted photo absent", (await api(target, control.token, `/api/photos/${disposable.photoId}`)).status === 404);
  out.completedUtc = new Date().toISOString();
  save();
  await signOut();
  console.log(`Scenario ${key.toUpperCase()}: ${out.checks.length} baseline checks passed; 3 seed photos ready`);
}
