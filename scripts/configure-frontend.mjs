// Writes public connection settings only. Never accepts AWS keys or tokens.
import { writeFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const required = (name, pattern) => {
  const value = process.env[name] || "";
  if (!pattern.test(value)) throw new Error(`Invalid or missing ${name}`);
  return value;
};
const region = required("AWS_REGION", /^[a-z]{2}-[a-z]+-\d$/);
const api = required("FRONTEND_API_URL", /^https:\/\/[a-z0-9]+\.execute-api\.[a-z0-9-]+\.amazonaws\.com$/);
const pool = required("COGNITO_USER_POOL_ID", /^[a-z]{2}-[a-z]+-\d_[A-Za-z0-9]+$/);
const client = required("COGNITO_CLIENT_ID", /^[a-z0-9]{1,128}$/);
if (!pool.startsWith(`${region}_`) || !api.includes(`.${region}.amazonaws.com`)) {
  throw new Error("Frontend region settings do not match");
}
writeFileSync(fileURLToPath(new URL("../frontend/js/config.js", import.meta.url)),
  `export const API_BASE_URL = ${JSON.stringify(api)};\n` +
  `export const COGNITO_CONFIG = ${JSON.stringify({ region, userPoolId: pool, userPoolClientId: client })};\n`);
