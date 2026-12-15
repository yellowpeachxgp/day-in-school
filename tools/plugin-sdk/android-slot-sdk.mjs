// 开发工具适配层。只消费已经验签和授权的快照，不安装、不执行、不返回文件内容。
import { readFileSync } from "node:fs";

const read = relative => readFileSync(new URL(relative, import.meta.url), "utf8");
const matrix = JSON.parse(read("../../core/ui-runtime/src/main/resources/cis-plugin-sdk/android-slot-matrix.json"));

// 供 init 使用，与签名安装回归直接读取同一组示例文件。
export function buildAndroidTemplate(pluginId = "org.example.campus-help") {
  const { entry_artifacts, ...manifestDraft } = JSON.parse(read("./campus-service/manifest.json"));
  manifestDraft.plugin_id = pluginId;
  const artifacts = Object.fromEntries(entry_artifacts.map(({ path }) => [path, read("./campus-service/" + path)]));
  return { manifestDraft, artifacts };
}

export function androidSlots() {
  return matrix.slots.map(row => ({ ...row, routes: [...row.routes] }));
}

const denied = (error_code, error) => ({ allowed: false, error_code, error });
const invalid = message => denied("PLUGIN_COMMAND_TARGET_INVALID", message);
const permission = () => denied("PLUGIN_PERMISSION_DENIED", "请在扩展管理中检查授权");

// 接收宿主已经选中的可见卡片及其操作。显式传递当前绑定，缺失时一律没有站内路由。
// 不根据插件要求推断用户已授权，不用调用者提供的目标替换签名声明。
export function simulateAndroidAction({
  manifest, slotId, cardId, commandName, status, grantedPermissions = [], boundRoutes = [],
  signedArtifactPaths = [], cardIndex = 0, card
}) {
  const slot = matrix.slots.find(row => row.id === slotId);
  if (!slot) return denied("PLUGIN_SLOT_UNKNOWN", matrix.messages.unknown_slot);
  const unavailable = () => denied("PLUGIN_SLOT_UNAVAILABLE", matrix.messages.unavailable);
  if (!["ENABLED", "PENDING_PERMISSION_REVIEW"].includes(status) ||
      !Number.isInteger(cardIndex) || cardIndex < 0 || cardIndex >= slot.max_items) return unavailable();
  const declared = manifest.ui_slots.filter(row => row.slot_id === slotId && row.card_id === cardId);
  if (declared.length !== 1) return unavailable();
  if (!grantedPermissions.includes("ui.slot.render")) return denied("PLUGIN_PERMISSION_DENIED", matrix.messages.missing_render);
  if (card == null) {
    // 仅在没有显式卡片时使用清单回退。无效卡片应由上层解码器报告错误。
    if (declared[0].action_command !== commandName) return unavailable();
  } else {
    const component = cardId.toLowerCase().replace(/[^a-z0-9-]/g, "-").replace(/-+/g, "-")
      .replace(/^-|-$/g, "").slice(0, 80) || "extension-card";
    if (card.slot !== slotId || card.component_id !== component || !Array.isArray(card.nodes) ||
        !card.nodes.slice(0, slot.max_nodes).some(node => node.kind === "ActionButton" && node.command === commandName)) {
      return unavailable();
    }
  }
  const declarations = manifest.commands.filter(item => item.name === commandName);
  if (declarations.length === 0) return denied("PLUGIN_COMMAND_UNKNOWN", "扩展未声明此命令");
  if (declarations.length !== 1 || !matrix.commands.includes(declarations[0].type)) {
    return denied("PLUGIN_COMMAND_UNSUPPORTED", "命令重复或类型不受支持");
  }
  const command = declarations[0];
  const required = command.required_permission;
  if (required != null && (!required.trim() || !grantedPermissions.includes(required))) return permission();
  if (command.type === "open_host_route") {
    const route = command.route;
    if (!route || route.length > 120 || /[ \\\p{Cc}]/u.test(route)) return invalid("站内路由格式非法");
    if (!slot.routes.includes(route) || !boundRoutes.includes(route)) {
      return denied("PLUGIN_ROUTE_DENIED", matrix.messages.route_denied);
    }
    return { allowed: true, type: command.type, route };
  }
  if (command.type === "show_data") {
    const path = command.artifact_path;
    if (!path || path.length > 240 || path.includes("\\") || path.includes("..") ||
        path.split("/").some(segment => !segment.trim() || segment === "." || segment.length > 80)) {
      return invalid("show_data artifact_path 不安全");
    }
    if (path.includes(".") && matrix.non_display_extensions.includes(path.slice(path.lastIndexOf(".") + 1).toLowerCase())) {
      return invalid(matrix.messages.program_file);
    }
    if (!manifest.entry_artifacts?.some(entry => entry.path === path) || !signedArtifactPaths.includes(path)) {
      return invalid(matrix.messages.missing_data);
    }
    return { allowed: true, type: command.type, artifact_path: path };
  }
  if (command.type !== "open_url") return denied("PLUGIN_COMMAND_UNSUPPORTED", "此操作不可用");
  if (!grantedPermissions.includes("network.request")) return permission();
  // 保留显式端口，禁止地址解析器自动修补空白、反斜线和空片段。
  const url = command.url;
  const parts = typeof url === "string" && /^https:\/\/([a-z0-9.-]+)(?::([0-9]+))?(?:[/?]|$)/i.exec(url);
  if (!parts || /[\s\\#]|%(?![a-f0-9]{2})/i.test(url)) return invalid("仅允许合法的 HTTPS 链接");
  try {
    if (new URL(url).protocol !== "https:") return invalid("仅允许 HTTPS 链接");
  } catch {
    return invalid("链接格式非法");
  }
  const origin = "https://" + parts[1].toLowerCase() + (parts[2] == null ? "" : ":" + Number(parts[2]));
  if (!manifest.allowed_origins.some(item => item.toLowerCase().replace(/\/$/, "") === origin)) {
    return denied("PLUGIN_ORIGIN_DENIED", "链接来源未获准");
  }
  return { allowed: true, type: command.type, url };
}
