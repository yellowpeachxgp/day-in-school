#!/usr/bin/env python3
"""W6-05 AC-35 evidence tool: entry-level comparison of two APK files.

The whole-file SHA-256 comparison alone cannot explain *why* two builds differ,
so this tool classifies every zip entry pair as identical / content-different /
metadata-different / only-in-one-side. The JSON report is the evidence artifact
cited by the zero-host proof: it makes visible exactly which entries are stable
across independent builds and which (if any) carry build noise such as timestamps.
"""
import hashlib
import json
import sys
import zipfile


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        while True:
            chunk = handle.read(1024 * 1024)
            if not chunk:
                break
            digest.update(chunk)
    return digest.hexdigest()


def entry_index(path):
    entries = {}
    with zipfile.ZipFile(path) as archive:
        for info in archive.infolist():
            data = archive.read(info.filename)
            entries[info.filename] = {
                "sha256": hashlib.sha256(data).hexdigest(),
                "size": len(data),
                "compress_type": info.compress_type,
                "date_time": list(info.date_time),
                "external_attr": info.external_attr,
                "crc": format(info.CRC, "08x"),
            }
    return entries


def compare(path_a, path_b):
    report = {
        "apk_a": path_a,
        "apk_b": path_b,
        "whole_file_sha256": {"a": sha256_file(path_a), "b": sha256_file(path_b)},
    }
    entries_a = entry_index(path_a)
    entries_b = entry_index(path_b)
    names_a = set(entries_a)
    names_b = set(entries_b)
    only_a = sorted(names_a - names_b)
    only_b = sorted(names_b - names_a)
    identical = []
    content_different = []
    metadata_different = []
    for name in sorted(names_a & names_b):
        ea = entries_a[name]
        eb = entries_b[name]
        if ea["sha256"] == eb["sha256"]:
            meta_keys = ("compress_type", "date_time", "external_attr")
            if all(ea[k] == eb[k] for k in meta_keys):
                identical.append(name)
            else:
                metadata_different.append({
                    "entry": name,
                    "a": {k: ea[k] for k in meta_keys},
                    "b": {k: eb[k] for k in meta_keys},
                })
        else:
            content_different.append({
                "entry": name,
                "a": {"sha256": ea["sha256"], "size": ea["size"]},
                "b": {"sha256": eb["sha256"], "size": eb["size"]},
            })
    report["whole_file_identical"] = (
        report["whole_file_sha256"]["a"] == report["whole_file_sha256"]["b"]
    )
    report["entry_count"] = {"a": len(names_a), "b": len(names_b)}
    report["only_in_a"] = only_a
    report["only_in_b"] = only_b
    report["entries_identical_count"] = len(identical)
    report["entries_content_different"] = content_different
    report["entries_metadata_different"] = metadata_different
    report["entries_identical"] = identical
    report["all_entries_identical"] = (
        not only_a and not only_b and not content_different and not metadata_different
    )
    report["all_content_identical"] = (
        not only_a and not only_b and not content_different
    )
    return report


def main():
    if len(sys.argv) != 4:
        sys.stderr.write("usage: compare-apk.py <apk-a> <apk-b> <report-json-out>\n")
        return 64
    report = compare(sys.argv[1], sys.argv[2])
    with open(sys.argv[3], "w", encoding="utf-8") as handle:
        json.dump(report, handle, indent=2, ensure_ascii=False)
        handle.write("\n")
    summary = {
        "whole_file_identical": report["whole_file_identical"],
        "all_entries_identical": report["all_entries_identical"],
        "all_content_identical": report["all_content_identical"],
        "entries_identical_count": report["entries_identical_count"],
        "content_different_count": len(report["entries_content_different"]),
        "metadata_different_count": len(report["entries_metadata_different"]),
        "only_in_a_count": len(report["only_in_a"]),
        "only_in_b_count": len(report["only_in_b"]),
    }
    sys.stdout.write(json.dumps(summary, indent=2) + "\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
