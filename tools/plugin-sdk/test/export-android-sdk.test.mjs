import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import test from "node:test";
import { fileURLToPath, pathToFileURL } from "node:url";
import { matrix, template } from "../android-assets.mjs";
import { androidSlots, buildAndroidTemplate } from "../android-slot-sdk.mjs";

test("从独立目录导入的 SDK 与宿主矩阵、示例和路由一致", async () => {
  const root = mkdtempSync(join(tmpdir(), "cis-android-sdk-"));
  try {
    const out = join(root, "android");
    const exporter = fileURLToPath(new URL("../export-android-sdk.mjs", import.meta.url));
    const run = () => execFileSync(process.execPath, [exporter, out], { cwd: root, stdio: "pipe" });
    run();
    assert.throws(run);
    const assets = await import(pathToFileURL(join(out, "android-assets.mjs")).href);
    const sdk = await import(pathToFileURL(join(out, "android-slot-sdk.mjs")).href);
    assert.deepEqual(assets.matrix, matrix);
    assert.deepEqual(assets.template, template);
    assert.deepEqual(sdk.androidSlots(), androidSlots());
    assert.deepEqual(sdk.buildAndroidTemplate(), buildAndroidTemplate());
    const { manifestDraft, artifacts } = sdk.buildAndroidTemplate();
    const input = {
      manifest: manifestDraft, slotId: "home.cards", cardId: "home-help", commandName: "catalog",
      card: JSON.parse(artifacts["cards/home-help.json"]), status: "ENABLED",
      grantedPermissions: ["ui.slot.render"], boundRoutes: ["library.catalog"]
    };
    assert.equal(sdk.simulateAndroidAction(input).route, "library.catalog");
    assert.equal(sdk.simulateAndroidAction({ ...input, boundRoutes: [] }).error_code, "PLUGIN_ROUTE_DENIED");
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});
