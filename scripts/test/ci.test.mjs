import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import path from "node:path";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ciYmlPath = path.resolve(__dirname, "../../.github/workflows/ci.yml");

function extractCiPassScript() {
  const yml = readFileSync(ciYmlPath, "utf8");
  const lines = yml.split(/\r?\n/);
  const startIdx = lines.findIndex((l) => l.trim() === "# ci-pass script: begin");
  const endIdx = lines.findIndex((l) => l.trim() === "# ci-pass script: end");
  assert.ok(startIdx !== -1, "Missing '# ci-pass script: begin' marker in ci.yml");
  assert.ok(endIdx !== -1 && endIdx > startIdx, "Missing '# ci-pass script: end' marker in ci.yml");

  const blockLines = lines.slice(startIdx + 1, endIdx);
  const minIndent = Math.min(
    ...blockLines.filter((l) => l.trim().length > 0).map((l) => l.match(/^\s*/)[0].length)
  );
  return blockLines.map((l) => l.slice(minIndent)).join("\n");
}

const ciPassScript = extractCiPassScript();

function runCiPass(envOverrides) {
  const env = {
    ...process.env,
    EVENT_NAME: "pull_request",
    LINUX_RESULT: "success",
    WINDOWS_TESTS_RESULT: "success",
    WINDOWS_RELEASE_MSI_RESULT: "success",
    WINDOWS_DEV_MSI_RESULT: "success",
    MACOS_RESULT: "skipped",
    ...envOverrides,
  };
  return spawnSync("bash", ["-e", "-u", "-o", "pipefail", "-c", ciPassScript], {
    env,
    encoding: "utf8",
  });
}

test("passes when required jobs succeed and macos is skipped on pull_request", () => {
  const r = runCiPass({ EVENT_NAME: "pull_request", MACOS_RESULT: "skipped" });
  assert.equal(r.status, 0, r.stderr + r.stdout);
});

test("passes when required jobs and macos all succeed on workflow_dispatch", () => {
  const r = runCiPass({ EVENT_NAME: "workflow_dispatch", MACOS_RESULT: "success" });
  assert.equal(r.status, 0, r.stderr + r.stdout);
});

const requiredJobs = [
  "LINUX_RESULT",
  "WINDOWS_TESTS_RESULT",
  "WINDOWS_RELEASE_MSI_RESULT",
  "WINDOWS_DEV_MSI_RESULT",
];

for (const jobVar of requiredJobs) {
  for (const badStatus of ["failure", "cancelled", "skipped"]) {
    test(`fails when ${jobVar} is ${badStatus}`, () => {
      const r = runCiPass({ [jobVar]: badStatus });
      assert.equal(r.status, 1, `Expected exit 1 when ${jobVar}=${badStatus}, got ${r.status}`);
    });
  }
}

for (const badStatus of ["failure", "cancelled"]) {
  test(`fails when MACOS_RESULT is ${badStatus} on pull_request`, () => {
    const r = runCiPass({ EVENT_NAME: "pull_request", MACOS_RESULT: badStatus });
    assert.equal(r.status, 1, `Expected exit 1 when MACOS_RESULT=${badStatus}, got ${r.status}`);
  });
}

test("fails when MACOS_RESULT is skipped on workflow_dispatch", () => {
  const r = runCiPass({ EVENT_NAME: "workflow_dispatch", MACOS_RESULT: "skipped" });
  assert.equal(r.status, 1, `Expected exit 1 when MACOS_RESULT=skipped on workflow_dispatch, got ${r.status}`);
});
