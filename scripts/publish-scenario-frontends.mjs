// Run after applying the research scenarios, with the coordinator AWS profile.
import { spawnSync } from "node:child_process";
import { existsSync, readFileSync, writeFileSync, unlinkSync, readdirSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { resolve } from "node:path";

const repo = fileURLToPath(new URL("..", import.meta.url));
function run(command, args, options = {}) {
  const result = spawnSync(command, args, { cwd: repo, env: process.env, encoding: "utf8", ...options });
  if (result.status !== 0) throw new Error(`${command} failed: ${result.stderr || result.stdout || result.error}`);
  return result.stdout;
}
const targets = JSON.parse(run("terraform", ["-chdir=infra/terraform", "output", "-json", "research_scenarios"]));
if (Object.keys(targets).sort().join(",") !== "a,b,c") throw new Error("Expected applied scenarios a,b,c");
const config = resolve(repo, "frontend/js/config.js");
const previous = existsSync(config) ? readFileSync(config) : null;
try {
  for (const [key, target] of Object.entries(targets)) {
    if (target.environment !== `research-${key}` || !target.frontend_bucket.startsWith(`capstone-gallery-research-${key}-frontend-`)) {
      throw new Error(`Unexpected destination for ${key}`);
    }
    run("node", ["scripts/configure-frontend.mjs"], { env: { ...process.env, AWS_REGION: "ap-northeast-2", FRONTEND_API_URL: target.api_url, COGNITO_USER_POOL_ID: target.user_pool_id, COGNITO_CLIENT_ID: target.client_id } });
    const output = `dist/scenario-${key}`;
    console.log(run("npm", ["run", "build", "--", "--outDir", output], { cwd: resolve(repo, "frontend") }));
    const dir = resolve(repo, "frontend", output);
    const bundle = readdirSync(resolve(dir, "assets")).filter(name => name.endsWith(".js")).map(name => readFileSync(resolve(dir, "assets", name), "utf8")).join("\n");
    for (const value of [target.api_url, target.user_pool_id, target.client_id]) {
      if (!bundle.includes(value)) throw new Error(`Built scenario ${key} is missing its connection configuration`);
    }
    console.log(run("aws", ["s3", "sync", dir, `s3://${target.frontend_bucket}/`, "--region", "ap-northeast-2", "--cache-control", "no-cache", "--no-progress"]));
    run("aws", ["cloudfront", "create-invalidation", "--distribution-id", target.frontend_distribution_id, "--paths", "/*"]);
    console.log(`Scenario ${key.toUpperCase()}: ${target.frontend_url}`);
  }
} finally {
  if (previous) writeFileSync(config, previous);
  else if (existsSync(config)) unlinkSync(config);
}
