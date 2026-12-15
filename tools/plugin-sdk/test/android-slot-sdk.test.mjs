import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import test from "node:test";
import { androidSlots, buildAndroidTemplate, simulateAndroidAction } from "../android-slot-sdk.mjs";

const bindings = JSON.parse(readFileSync(new URL("host-bindings.json", import.meta.url), "utf8"));

test("默认模板和可见路由均按次复制", () => {
  const example = buildAndroidTemplate("org.example.other");
  example.manifestDraft.permissions.push("network.request");
  example.artifacts["assets/service.txt"] = "";
  androidSlots()[0].routes.push("home.today");
  assert.equal(buildAndroidTemplate().manifestDraft.plugin_id, "org.example.campus-help");
  assert.deepEqual(buildAndroidTemplate().manifestDraft.permissions, ["ui.slot.render"]);
  assert.ok(buildAndroidTemplate().artifacts["assets/service.txt"]);
  assert.ok(!androidSlots()[0].routes.includes("home.today"));
});

test("六个槽位和正式页面提供的回调完全一致", () => {
  assert.deepEqual(Object.fromEntries(androidSlots().map(row => [row.id, row.routes])), bindings);
  assert.deepEqual(androidSlots().filter(row => row.requires_binding).map(row => row.id), ["library.actions"]);
});

for (const [slotId, boundRoutes] of Object.entries(bindings)) {
  test(slotId + " 只允许矩阵和当前回调同时提供的入口", () => {
    const action = (command, changes = {}) => simulateAndroidAction({
      manifest: {
        ui_slots: [{ slot_id: slotId, card_id: "help", action_command: "click" }],
        commands: [{ name: "click", ...command }],
        entry_artifacts: [{ path: "assets/service.txt" }, { path: "dist/index.mjs" }],
        allowed_origins: ["https://service.example"]
      },
      status: "ENABLED", slotId, cardId: "help", commandName: "click",
      signedArtifactPaths: ["assets/service.txt", "dist/index.mjs"],
      grantedPermissions: ["ui.slot.render", "network.request"], boundRoutes, ...changes
    });
    const site = { type: "open_url", url: "https://service.example/info" };
    const data = { type: "show_data", artifact_path: "assets/service.txt" };
    const route = value => ({ type: "open_host_route", route: value });
    assert.equal(action(site).allowed, true);
    assert.equal(action(site, { grantedPermissions: ["ui.slot.render"] }).error_code, "PLUGIN_PERMISSION_DENIED");
    assert.equal(action({ ...site, url: "https://other.example/info" }).error_code, "PLUGIN_ORIGIN_DENIED");
    assert.equal(action(data).allowed, true);
    assert.equal(action(data, { signedArtifactPaths: [] }).error_code, "PLUGIN_COMMAND_TARGET_INVALID");
    assert.equal(action(data, { grantedPermissions: [] }).error_code, "PLUGIN_PERMISSION_DENIED");
    assert.equal(action(data, { status: "DISABLED" }).error_code, "PLUGIN_SLOT_UNAVAILABLE");
    assert.equal(action(data, { cardIndex: 9 }).error_code, "PLUGIN_SLOT_UNAVAILABLE");
    assert.equal(action({ ...data, artifact_path: "dist/index.mjs" }).error_code, "PLUGIN_COMMAND_TARGET_INVALID");
    for (const target of boundRoutes) {
      assert.equal(action(route(target)).allowed, true);
      assert.equal(action(route(target), { boundRoutes: [] }).error_code, "PLUGIN_ROUTE_DENIED");
    }
    const other = boundRoutes.includes("parcel.hub") ? "home.today" : "parcel.hub";
    assert.equal(action(route(other), { boundRoutes: [other] }).error_code, "PLUGIN_ROUTE_DENIED");
  });
}

test("借阅示例只展示数据，超出节点上限的按钮不报告成功", () => {
  const { manifestDraft, artifacts } = buildAndroidTemplate();
  const signedArtifactPaths = Object.keys(artifacts);
  const manifest = { ...manifestDraft, entry_artifacts: signedArtifactPaths.map(path => ({ path })) };
  assert.deepEqual(manifest.permissions, ["ui.slot.render"]);
  assert.match(artifacts["assets/service.txt"], /模拟校区图书馆二楼咨询台/);
  assert.match(artifacts["assets/service.txt"], /下一步/);
  assert.ok(signedArtifactPaths.every(path => !path.endsWith(".mjs")));
  for (const slot of manifest.ui_slots) {
    const card = JSON.parse(artifacts["cards/" + slot.card_id + ".json"]);
    const input = {
      manifest, slotId: slot.slot_id, cardId: slot.card_id, card, commandName: slot.action_command,
      status: "ENABLED", grantedPermissions: manifest.permissions, boundRoutes: bindings[slot.slot_id], signedArtifactPaths
    };
    assert.equal(simulateAndroidAction(input).allowed, true);
    assert.equal(simulateAndroidAction({ ...input, grantedPermissions: [] }).error_code, "PLUGIN_PERMISSION_DENIED");
    card.nodes.unshift(...Array(8).fill({ kind: "Text", label: "说明" }));
    assert.equal(simulateAndroidAction(input).error_code, "PLUGIN_SLOT_UNAVAILABLE");
  }
});
