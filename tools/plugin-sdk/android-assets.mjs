import { readFileSync } from "node:fs";

const read = relative => readFileSync(new URL(relative, import.meta.url), "utf8");
export const matrix = JSON.parse(read("../../core/ui-runtime/src/main/resources/cis-plugin-sdk/android-slot-matrix.json"));
const { entry_artifacts, ...manifestDraft } = JSON.parse(read("./campus-service/manifest.json"));
const files = ["assets/service.txt", "cards/campus-help.json", "cards/home-help.json"];
if (entry_artifacts.map(row => row.path).join("\n") !== files.join("\n")) {
  throw new Error("示例产物清单已变化，请核对导出的文件");
}
export const template = {
  manifestDraft,
  artifacts: Object.fromEntries(files.map(path => [path, read("./campus-service/" + path)]))
};
