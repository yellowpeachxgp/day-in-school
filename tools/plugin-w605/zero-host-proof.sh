#!/usr/bin/env bash
# W6-05 AC-35 strict zero-host-modification proof (Android).
#
# Methodology (replaces the retired same-commit HEAD^{tree} self-proof, which
# carried no probative force):
#   1. Check out the clean host source at a main commit that does not contain
#      W6-05 (tree A) and a second copy of the exact same commit (tree B).
#   2. Inject the third-party plugin package zips into tree B at three
#      representative in-repo locations (repo root examples/, inside the app
#      module, inside the ui-runtime module). Tree A stays pristine.
#   3. Build :app:assembleDebug in both trees with --no-build-cache so every
#      task really executes from source (no cache hits can masquerade as
#      equality), then compare the two APKs entry by entry.
#   4. If the whole APKs differ, build a control copy A2 of the same pristine
#      source only as diagnostic evidence. AC-35 requires the Debug APK SHA-256
#      to be identical; content-level equality or a noise explanation is not a
#      passing substitute. Entries stable across A/A2 but different in B are
#      plugin interference; entries unstable across A/A2 mean the build was not
#      reproducible enough to carry the required proof. Both outcomes fail.
#   5. Full-coverage untracked-file audit: after each build, git status must
#      show no unexpected untracked/modified source files in tree A, and only
#      the injected plugin zips in tree B.
#
# The proof never inspects HEAD^{tree} of the branch under review; the plugin
# packages are pure runtime data and the comparison target is the host binary
# built from main with and without their presence.
set -Eeuo pipefail

usage() {
  cat >&2 <<'USAGE'
usage: zero-host-proof.sh --main-sha SHA --plugin-dir DIR --evidence-dir DIR [--work-dir DIR] [--repo-git-dir DIR]

required:
  --main-sha SHA       clean host source commit (must not contain W6-05)
  --plugin-dir DIR     directory with the third-party plugin .zip files to inject
  --evidence-dir DIR   output directory for APKs, reports and evidence JSON
optional:
  --work-dir DIR       scratch directory for worktrees (default: mktemp -d)
  --repo-git-dir DIR   git common dir to create worktrees from (default: auto-detect)
USAGE
}

main_sha=
plugin_dir=
evidence_dir=
work_dir=
repo_git_dir=
while [ "$#" -gt 0 ]; do
  case "$1" in
    --main-sha) main_sha=$2; shift 2 ;;
    --plugin-dir) plugin_dir=$2; shift 2 ;;
    --evidence-dir) evidence_dir=$2; shift 2 ;;
    --work-dir) work_dir=$2; shift 2 ;;
    --repo-git-dir) repo_git_dir=$2; shift 2 ;;
    *) echo "unknown argument: $1" >&2; usage; exit 64 ;;
  esac
done
[ -n "$main_sha" ] || { usage; exit 64; }
[ -d "$plugin_dir" ] || { echo "plugin dir missing: $plugin_dir" >&2; exit 64; }
[ -n "$evidence_dir" ] || { usage; exit 64; }

script_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
compare_py="$script_dir/compare-apk.py"
# The strict proof script itself lives in the host branch checkout. Use that
# checkout for the non-vacuous production-source special-casing scan; scanning
# only the pristine main control tree would prove nothing about the branch
# under review.
branch_root=$(CDPATH= cd -- "$script_dir/../.." && pwd)

if [ -z "$repo_git_dir" ]; then
  repo_git_dir=$(git rev-parse --git-common-dir 2>/dev/null || true)
fi
[ -n "$repo_git_dir" ] || { echo "cannot resolve --repo-git-dir" >&2; exit 64; }
repo_git_dir=$(CDPATH= cd -- "$repo_git_dir" && pwd)

if [ -z "$work_dir" ]; then
  work_dir=$(mktemp -d "${TMPDIR:-/tmp}/w605-zero-host-proof.XXXXXX")
fi
mkdir -p "$work_dir" "$evidence_dir"
work_dir=$(CDPATH= cd -- "$work_dir" && pwd)
evidence_dir=$(CDPATH= cd -- "$evidence_dir" && pwd)

tree_a="$work_dir/tree-a"
tree_b="$work_dir/tree-b"
tree_a2="$work_dir/tree-a2-control"

zip_count=$(find "$plugin_dir" -maxdepth 1 -name '*.zip' | wc -l | tr -d ' ')
[ "$zip_count" -gt 0 ] || { echo "no .zip plugin packages in $plugin_dir" >&2; exit 64; }

add_worktree() {
  git --git-dir="$repo_git_dir" worktree add --detach "$1" "$main_sha" >/dev/null
}

remove_worktrees() {
  for tree in "$tree_a" "$tree_b" "$tree_a2"; do
    if [ -d "$tree" ]; then
      git --git-dir="$repo_git_dir" worktree remove --force "$tree" >/dev/null 2>&1 || true
    fi
  done
  git --git-dir="$repo_git_dir" worktree prune >/dev/null 2>&1 || true
}
trap remove_worktrees EXIT

build_tree() {
  local tree=$1
  local label=$2
  echo "[zero-host-proof] building $label at $tree"
  if command -v cis-gradle >/dev/null 2>&1; then
    ( cd "$tree" && cis-gradle --no-build-cache :app:assembleDebug )
  else
    ( cd "$tree" && ./gradlew --no-build-cache :app:assembleDebug )
  fi
  local apk="$tree/app/build/outputs/apk/debug/app-debug.apk"
  [ -f "$apk" ] || { echo "[zero-host-proof] ERROR: APK missing for $label" >&2; return 1; }
  cp "$apk" "$evidence_dir/app-debug-$label.apk"
  sha256sum "$evidence_dir/app-debug-$label.apk" | sed "s/^/[zero-host-proof] sha256 $label: /"
}

untracked_audit() {
  # Full-coverage audit of non-ignored working-tree changes. Build outputs are
  # gitignored, so anything listed here is source-tree interference. -uall
  # expands untracked directories so no file can hide inside a collapsed entry.
  git -C "$1" status --porcelain -uall | LC_ALL=C sort
}

echo "[zero-host-proof] main_sha=$main_sha"
echo "[zero-host-proof] repo_git_dir=$repo_git_dir"
echo "[zero-host-proof] plugin zips: $zip_count"
ls -la "$plugin_dir" | sed 's/^/[zero-host-proof] plugin-dir: /'

remove_worktrees
add_worktree "$tree_a"
add_worktree "$tree_b"

# Inject plugin packages into tree B at three representative locations: the
# repo root examples/ directory, inside the app module, and inside the
# ui-runtime library module. None of them may influence the host binary.
inject_root="$tree_b/examples/w605-plugin-fixtures"
inject_app="$tree_b/app/w605-plugin-fixtures"
inject_module="$tree_b/core/ui-runtime/w605-plugin-fixtures"
mkdir -p "$inject_root" "$inject_app" "$inject_module"
for zip in "$plugin_dir"/*.zip; do
  cp "$zip" "$inject_root/"
  cp "$zip" "$inject_app/"
  cp "$zip" "$inject_module/"
done

echo "[zero-host-proof] untracked audit before build (tree A):"
untracked_audit "$tree_a" | sed 's/^/  A: /' || true
echo "[zero-host-proof] untracked audit before build (tree B):"
untracked_audit "$tree_b" | sed 's/^/  B: /' || true

build_tree "$tree_a" "clean"
build_tree "$tree_b" "with-plugins"

python3 "$compare_py" "$evidence_dir/app-debug-clean.apk" "$evidence_dir/app-debug-with-plugins.apk"   "$evidence_dir/compare-clean-vs-with-plugins.json" | sed 's/^/[zero-host-proof] compare A-B: /'

whole_equal=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["whole_file_identical"])' "$evidence_dir/compare-clean-vs-with-plugins.json")

control_needed=False
if [ "$whole_equal" != "True" ]; then
  control_needed=True
  echo "[zero-host-proof] whole-file APKs differ; building control copy A2 of the same pristine source"
  add_worktree "$tree_a2"
  build_tree "$tree_a2" "control"
  python3 "$compare_py" "$evidence_dir/app-debug-clean.apk" "$evidence_dir/app-debug-control.apk"     "$evidence_dir/compare-clean-vs-control.json" | sed 's/^/[zero-host-proof] compare A-A2: /'
fi

# E3 zero host special-casing scan: no production source file (any module's
# src/main) may reference the plugin ids or publisher ids of the W6-05 examples.
# Scan both the pristine control tree and, crucially, the branch checkout under
# review. Scanning only clean main would be vacuous because main is already
# defined as not containing this branch.
scan_plugin_specific_markers() {
  local root=$1
  (
    cd "$root" && grep -rIl \
      -e 'cn.edu.haut.repair-club' \
      -e 'org.thirdparty.study-room' \
      -e 'org.thirdparty.weak-open-url-probe' \
      -e 'w605-official-repair-club-example' \
      -e 'w605-third-party-example-publisher' \
      --include='*.kt' --include='*.kts' --include='*.xml' --include='*.json' \
      . 2>/dev/null | grep '/src/main/' || true
  )
}

echo "[zero-host-proof] scanning clean-main and branch production sources for plugin-specific markers"
clean_special_casing_hits=$(scan_plugin_specific_markers "$tree_a")
branch_special_casing_hits=$(scan_plugin_specific_markers "$branch_root")
printf '%s' "$clean_special_casing_hits" > "$evidence_dir/special-casing-clean-main.txt"
printf '%s' "$branch_special_casing_hits" > "$evidence_dir/special-casing-branch.txt"
if [ -n "$clean_special_casing_hits" ]; then
  echo "[zero-host-proof] FAIL: clean-main production sources reference plugin-specific markers:" >&2
  printf '%s
' "$clean_special_casing_hits" >&2
fi
if [ -n "$branch_special_casing_hits" ]; then
  echo "[zero-host-proof] FAIL: branch production sources reference plugin-specific markers:" >&2
  printf '%s
' "$branch_special_casing_hits" >&2
fi
if [ -z "$clean_special_casing_hits" ] && [ -z "$branch_special_casing_hits" ]; then
  echo "[zero-host-proof] special-casing scan clean (0 hits in clean-main and branch */src/main/)"
fi

echo "[zero-host-proof] untracked audit after build (tree A):"
audit_a_after=$(untracked_audit "$tree_a")
printf '%s
' "$audit_a_after" | sed 's/^/  A: /'
echo "[zero-host-proof] untracked audit after build (tree B):"
audit_b_after=$(untracked_audit "$tree_b")
printf '%s
' "$audit_b_after" | sed 's/^/  B: /'

python3 - "$evidence_dir" "$main_sha" "$control_needed" <<'PYEOF'
import json
import sys

evidence_dir, main_sha, control_needed = sys.argv[1], sys.argv[2], sys.argv[3] == "True"
ab = json.load(open(evidence_dir + "/compare-clean-vs-with-plugins.json"))
def hit_lines(name):
    text = open(evidence_dir + "/" + name, encoding="utf-8").read()
    return [line for line in text.splitlines() if line]

clean_scan_hits = hit_lines("special-casing-clean-main.txt")
branch_scan_hits = hit_lines("special-casing-branch.txt")
scan_ok = not clean_scan_hits and not branch_scan_hits
result = {
    "proof": "w605-zero-host-proof/v2",
    "methodology": "clean-main vs same-source-plus-plugin-zips independent --no-build-cache assembleDebug comparison; HEAD^{tree} self-proof retired",
    "main_sha": main_sha,
    "whole_file_identical": ab["whole_file_identical"],
    "all_content_identical": ab["all_content_identical"],
    "whole_file_sha256": ab["whole_file_sha256"],
    "content_different_entries": [d["entry"] for d in ab["entries_content_different"]],
    "metadata_different_entries": [d["entry"] for d in ab["entries_metadata_different"]],
    "only_in_a": ab["only_in_a"],
    "only_in_b": ab["only_in_b"],
    "special_casing_scan": {
        "scope": "*.kt/*.kts/*.xml/*.json below */src/main/ in clean-main control and in the branch checkout under review",
        "clean_main_hits": clean_scan_hits,
        "branch_hits": branch_scan_hits,
        "clean": scan_ok,
    },
}
if control_needed:
    ac = json.load(open(evidence_dir + "/compare-clean-vs-control.json"))
    noise_entries = sorted(d["entry"] for d in ac["entries_content_different"])
    interference = sorted(set(result["content_different_entries"]) - set(noise_entries))
    result["control"] = {
        "whole_file_identical": ac["whole_file_identical"],
        "content_noise_entries": noise_entries,
        "content_noise_entry_count": len(noise_entries),
        "diagnostic_only": True,
    }
    # AC-35 requires bit-identical SHA-256, so every A/B difference fails. The
    # control comparison only explains whether the failure looks like genuine
    # plugin interference or non-reproducible build noise; it never downgrades
    # the requirement to content-level equality.
    result["plugin_interference_entries"] = interference
    if interference:
        result["verdict"] = "FAIL_PLUGIN_INTERFERENCE"
        result["verdict_detail"] = "APK entries stable across pristine control rebuilds changed when plugin zips were present"
    else:
        result["verdict"] = "FAIL_BUILD_NOT_REPRODUCIBLE"
        result["verdict_detail"] = "clean and injected APKs are not bit-identical; control build attributes the difference to build noise, but AC-35 still requires equal SHA-256"
else:
    result["verdict"] = "PASS_BIT_EQUAL"
    result["verdict_detail"] = "whole APK bit-identical across independent builds; plugin package presence does not affect host binary"

if not scan_ok:
    result["verdict"] = "FAIL_PLUGIN_SPECIAL_CASING"
    result["verdict_detail"] = "production src/main sources reference plugin-specific markers; see special_casing_scan"
elif result["verdict"].startswith("PASS"):
    result["verdict_detail"] = result.get("verdict_detail", "") + "; clean-main and branch production src/main special-casing scans are clean"

with open(evidence_dir + "/zero-host-proof-evidence.json", "w", encoding="utf-8") as handle:
    json.dump(result, handle, indent=2, ensure_ascii=False)
    handle.write("\n")
print("[zero-host-proof] verdict=" + result["verdict"] + " detail=" + result.get("verdict_detail", ""))
PYEOF

# The untracked audit is part of the verdict: tree A must stay pristine and
# tree B may only ever show the injected plugin zips, never modifications.
if [ -n "$(printf '%s' "$audit_a_after" | tr -d '[:space:]')" ]; then
  echo "[zero-host-proof] FAIL: pristine tree A shows untracked/modified files after build" >&2
  exit 1
fi
non_injected_b=$(printf '%s
' "$audit_b_after" | grep '^' | grep -v '^?? examples/w605-plugin-fixtures/' | grep -v '^?? app/w605-plugin-fixtures/' | grep -v '^?? core/ui-runtime/w605-plugin-fixtures/' | grep -v '^$' || true)
if [ -n "$non_injected_b" ]; then
  echo "[zero-host-proof] FAIL: tree B shows non-injection source interference:" >&2
  printf '%s
' "$non_injected_b" >&2
  exit 1
fi

final_verdict=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["verdict"])' "$evidence_dir/zero-host-proof-evidence.json")
case "$final_verdict" in
  PASS*) echo "[zero-host-proof] RESULT: $final_verdict evidence=$evidence_dir/zero-host-proof-evidence.json" ;;
  *) echo "[zero-host-proof] RESULT: $final_verdict" >&2; exit 1 ;;
esac
