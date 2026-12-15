// 开发机将同源的判定与数据导出为可独立打包的模块。目标必须是新目录。
import { copyFileSync, mkdirSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { matrix, template } from "./android-assets.mjs";

const out = process.argv[2];
if (!out) throw new Error("请指定安卓 SDK 的新输出目录");
mkdirSync(out);
copyFileSync(new URL("./android-slot-sdk.mjs", import.meta.url), join(out, "android-slot-sdk.mjs"));
writeFileSync(join(out, "android-assets.mjs"),
  "// 安卓宿主矩阵和校园示例的生成副本，请从安卓仓重新导出。\n" +
  "export const matrix = " + JSON.stringify(matrix, null, 2) + ";\n" +
  "export const template = " + JSON.stringify(template, null, 2) + ";\n",
  { flag: "wx" }
);
