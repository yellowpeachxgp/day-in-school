#!/usr/bin/env bash
set -euo pipefail

# 仅预取本项目在 API 31、32、36 使用的运行包。缓存和备用源使用同一份固定摘要。
repo=${1:?需要指定隔离的本地仓库目录}
manifest=$(dirname "$0")/robolectric.sha256
# 当一个源明确限流时，本轮不再向它发送请求。另一已有源仍须核对相同摘要。
declare -A limited=()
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
    if [[ -n "${limited[$base]:-}" ]]; then
      continue
    fi
    # 禁用隐式重试，避免服务端建议的等待时长耗尽整条构建的时间。
    if status=$(curl --fail --silent --show-error --retry 0 --connect-timeout 15 --max-time 150 \
        --write-out '%{http_code}' "$base/$file" -o "$tmp"); then
      if [[ "$status" != 200 || "$(sha256sum <"$tmp" | cut -d' ' -f1)" != "$expected" ]]; then
        echo "测试依赖响应或摘要不符，核对其他源 $file" >&2
        continue
      fi
      mv "$tmp" "$target"
      break
    elif [[ "$status" == 429 ]]; then
      limited[$base]=1
      echo "测试依赖源已限流，本轮停止请求该源 $base" >&2
    fi
  done
  if [[ -f "$tmp" ]]; then
    echo "未取得通过摘要校验的测试依赖 $file" >&2
    exit 1
  fi
  trap - EXIT
done < "$manifest"
