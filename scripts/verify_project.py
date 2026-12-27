#!/usr/bin/env python3
"""Deterministic pre-release checks that don't need Android or a network."""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parent.parent
LOCALES = [
    "zh-CN", "zh-TW", "ja", "ko", "fr", "de", "es", "pt", "ru",
    "ar", "hi", "id", "tr", "it", "nl", "th", "vi",
]
FOLDERS = {
    "zh-CN": "values-zh-rCN", "zh-TW": "values-zh-rTW", "ja": "values-ja",
    "ko": "values-ko", "fr": "values-fr", "de": "values-de", "es": "values-es",
    "pt": "values-pt", "ru": "values-ru", "ar": "values-ar", "hi": "values-hi",
    "id": "values-in", "tr": "values-tr", "it": "values-it", "nl": "values-nl",
    "th": "values-th", "vi": "values-vi",
}
PH = re.compile(r"%[0-9]+\$[sd]|%%")


def strings(folder: Path) -> dict[str, str]:
    root = ET.parse(folder / "strings.xml").getroot()
    return {e.attrib["name"]: e.text or "" for e in root.findall("string")}


def main() -> int:
    errors: list[str] = []
    base = strings(ROOT / "app/src/main/res/values")
    if len(base) < 250:
        errors.append(f"base string catalog too small: {len(base)}")
    translations = 0
    for lang in LOCALES:
        folder = ROOT / "app/src/main/res" / FOLDERS[lang]
        if not folder.exists():
            errors.append(f"missing locale folder {FOLDERS[lang]}")
            continue
        translations += 1
        target = strings(folder)
        missing = set(base) - set(target)
        extra = set(target) - set(base)
        if missing:
            errors.append(f"{lang}: missing {len(missing)} keys: {sorted(missing)[:4]}")
        if extra:
            errors.append(f"{lang}: unexpected keys: {sorted(extra)[:4]}")
        for key, source in base.items():
            value = target.get(key, "")
            if not value.strip():
                errors.append(f"{lang}:{key} empty")
            if sorted(PH.findall(source)) != sorted(PH.findall(value)):
                errors.append(f"{lang}:{key} placeholder mismatch")
    if translations != len(LOCALES):
        errors.append(f"expected {len(LOCALES)} translated locales, found {translations}")

    repo = json.loads((ROOT / "i18n/en.json").read_text(encoding="utf-8"))
    if set(repo) != set(base):
        errors.append("i18n/en.json and values/strings.xml key sets differ")
    for lang in LOCALES:
        if set(json.loads((ROOT / f"i18n/{lang}.json").read_text(encoding="utf-8"))) != set(base):
            errors.append(f"i18n/{lang}.json key set differs")

    geo = json.loads((ROOT / "app/src/main/assets/geo/geo_catalog.json").read_text(encoding="utf-8"))
    countries = geo["countries"]
    regions = sum(len(c["regions"]) for c in countries)
    cities = sum(len(r["cities"]) for c in countries for r in c["regions"])
    if len(countries) < 160:
        errors.append(f"geographic country catalog too small: {len(countries)}")
    if cities < 1000:
        errors.append(f"geographic city catalog too small: {cities}")
    if "GeoNames" not in geo.get("source", ""):
        errors.append("geo source attribution missing")
    # There must be no bundled provider catalog: the UI starts at zero real nodes.
    bundled_node_files = list((ROOT / "app/src/main/assets").rglob("*node*"))
    if bundled_node_files:
        errors.append("unexpected bundled node data; real nodes must only be imported")

    required = [
        "app/src/main/java/com/iknalos/warpgo/WarpManager.kt",
        "app/src/main/java/com/iknalos/warpgo/WarpVpnService.kt",
        "core/warpcore/tunnel.go",
        "app/src/main/java/com/iknalos/warpgo/vpn/NodeProvider.kt",
        "app/src/main/java/com/iknalos/warpgo/vpn/NodeRepository.kt",
        "app/src/main/java/com/iknalos/warpgo/vpn/NodeSwitcher.kt",
        "app/src/main/java/com/iknalos/warpgo/vpn/CredentialVault.kt",
        "app/src/main/java/com/iknalos/warpgo/ui/home/HomeFragment.kt",
        "app/src/main/java/com/iknalos/warpgo/ui/nodes/NodesFragment.kt",
        "app/src/main/java/com/iknalos/warpgo/ui/network/NetworkFragment.kt",
        "app/src/main/java/com/iknalos/warpgo/ui/settings/SettingsFragment.kt",
    ]
    for path in required:
        if not (ROOT / path).exists():
            errors.append(f"missing required source: {path}")

    version_file = ROOT / "version.properties"
    if not version_file.exists():
        errors.append("missing version.properties")
    else:
        version_data = dict(
            line.split("=", 1) for line in version_file.read_text().splitlines() if "=" in line
        )
        version_name = version_data.get("versionName", "")
        version_code = version_data.get("versionCode", "")
        if not re.fullmatch(r"\d+\.\d+\.\d+", version_name):
            errors.append(f"invalid versionName: {version_name!r}")
        if not version_code.isdigit() or int(version_code) < 1:
            errors.append(f"invalid versionCode: {version_code!r}")
    if not (ROOT / "LICENSE").exists() or "MIT License" not in (ROOT / "LICENSE").read_text():
        errors.append("missing MIT LICENSE")
    for readme, required_text in [
        ("README.md", "not affiliated"),
        ("README.zh-CN.md", "没有关联"),
    ]:
        if not (ROOT / readme).exists() or required_text not in (ROOT / readme).read_text():
            errors.append(f"{readme} missing the unofficial-client disclaimer")
    cert_file = ROOT / "signing-cert.sha256"
    if not cert_file.exists() or not re.fullmatch(r"[0-9a-f]{64}", cert_file.read_text().strip()):
        errors.append("signing-cert.sha256 is not a valid SHA-256 fingerprint")

    print(f"version: {version_name} / {version_code}")
    print(f"locales: {translations + 1} (base + {translations} translations)")
    print(f"UI strings per locale: {len(base)}")
    print(f"geography: {len(countries)} countries / {regions} regions / {cities} cities")
    print("shipped provider node data: none (import-only by design)")
    if errors:
        print("\nFAILED:")
        for error in errors:
            print(" -", error)
        return 1
    print("\nAll offline project checks passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
