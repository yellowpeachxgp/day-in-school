#!/usr/bin/env bash
set -euo pipefail

# 仅验证本地合成响应，不发网络请求，也不使用正式缓存。
root=$(mktemp -d)
trap 'rm -rf -- "$root"' EXIT
cp "$(dirname "$0")/prepare-robolectric.sh" "$root/"
cd "$root"
export PATH="$root:$PATH"
export trace="$root/requests"
cat > curl <<'STUB'
#!/usr/bin/env bash
set -euo pipefail
echo "$*" >> "$trace"
[[ "$*" == *'--retry 0 '* ]] || exit 2
if [[ "$*" == *repo.maven.apache.org* ]]; then
  printf 429
  exit 22
fi
printf 200
printf '%s' "${body:-样本}" > "${!#}"
STUB
chmod +x curl
sum=$(printf 样本 | sha256sum | cut -d' ' -f1)
for ext in jar pom; do
  echo "$sum  org/robolectric/android-all-instrumented/12/android-all-instrumented-12.$ext"
done > robolectric.sha256
bash prepare-robolectric.sh "$root/cache"
[[ $(grep -c repo.maven.apache.org "$trace") == 1 ]]
[[ $(wc -l < "$trace") == 3 ]]
(cd cache && sha256sum --check --quiet ../robolectric.sha256)
bash prepare-robolectric.sh "$root/cache"
[[ $(wc -l < "$trace") == 3 ]]
if body=错误 bash prepare-robolectric.sh "$root/rejected"; then
  exit 1
fi
[[ -z "$(find rejected -type f -print -quit)" ]]
echo "限流切换、固定摘要、缓存命中与错误内容拒绝均通过"
