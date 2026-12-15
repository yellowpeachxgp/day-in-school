#!/usr/bin/env bash
set -euo pipefail

# 仅预取本项目在 API 31、32、36 使用的运行包。缓存和备用源使用同一份固定摘要。
repo=${1:?需要指定隔离的本地仓库目录}
manifest=$(dirname "$0")/robolectric.sha256
while read -r expected file; do
  [[ "$expected" =~ ^[a-f0-9]{64}$ && "$file" =~ ^org/robolectric/android-all-instrumented/[0-9.a-z-]+/android-all-instrumented-[0-9.a-z-]+\.(jar|pom)$ ]] || exit 2
  target="$repo/$file"
  mkdir -p "$(dirname "$target")"
  if [[ -f "$target" && "$(sha256sum <"$target" | cut -d' ' -f1)" == "$expected" ]]; then
    continue
  fi
  tmp=$(mktemp "$target.XXXXXX")
  trap 'rm -f -- "$tmp"' EXIT
  for base in https://repo.maven.apache.org/maven2 https://maven-central.storage-download.googleapis.com/maven2; do
    if curl --fail --silent --show-error --retry 2 --connect-timeout 15 --max-time 150 "$base/$file" -o "$tmp" &&
       [[ "$(sha256sum <"$tmp" | cut -d' ' -f1)" == "$expected" ]]; then
      mv "$tmp" "$target"
      break
    fi
  done
  if [[ -f "$tmp" ]]; then
    echo "未取得通过摘要校验的测试依赖 $file" >&2
    exit 1
  fi
  trap - EXIT
done < "$manifest"
