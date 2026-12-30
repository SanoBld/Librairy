#!/usr/bin/env python3
"""Writes iosApp/project.yml (read by XcodeGen): one iPhone app per folder of apps/.

  tools/ios_project.py [version] [build number]

The Swift shell (iosApp/Sources) is the same for every app: each target links its own SuiteKit framework.
Extra Info.plist keys come from app.properties, for example a permission text:
  iosInfo.NSMicrophoneUsageDescription=...
  iosInfo.UIBackgroundModes=["audio"]       (a value in brackets is a list)
"""
import json
import re
import sys
import xml.etree.ElementTree as ET

from apps import ROOT, all_ids, properties

OUT = ROOT / "iosApp"
# Android folder -> iPhone folder
LANGUAGES = {"values": "en", "values-zh": "zh-Hans"}


def localized_texts(app_id):
    """InfoPlist.strings in every language: the name under the icon (Android app_name strings) and the
    permission texts (apps/<id>/ios/permissions.json; the English ones are in app.properties)."""
    english = {k.removeprefix("iosInfo."): v for k, v in properties(app_id).items() if k.endswith("UsageDescription")}
    file = ROOT / "apps" / app_id / "ios/permissions.json"
    permissions = json.loads(file.read_text(encoding="utf-8")) if file.is_file() else {}
    languages = []
    for folder in sorted((ROOT / "apps" / app_id / "android/src/main/res").glob("values*")):
        strings = folder / "strings.xml"
        if not strings.is_file():
            continue
        name = next((s.text for s in ET.parse(strings).getroot() if s.get("name") == "app_name"), None)
        if not name:
            continue
        language = LANGUAGES.get(folder.name, folder.name.removeprefix("values-"))
        short = language.split("-")[0]
        texts = {"CFBundleDisplayName": name}
        texts.update({key: value if short == "en" else permissions[key][short] for key, value in english.items()})
        target = OUT / "generated" / app_id / f"{language}.lproj" / "InfoPlist.strings"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text("".join(f'"{k}" = {json.dumps(v, ensure_ascii=False)};\n' for k, v in texts.items()), encoding="utf-8")
        languages.append(language)
    return languages


def target(app_id):
    p = properties(app_id)
    languages = localized_texts(app_id)
    portrait, down, left, right = (
        f"UIInterfaceOrientation{o}" for o in ("Portrait", "PortraitUpsideDown", "LandscapeLeft", "LandscapeRight")
    )
    info = {
        "CFBundleDisplayName": p["name"],
        "CFBundleShortVersionString": "$(MARKETING_VERSION)",
        "CFBundleVersion": "$(CURRENT_PROJECT_VERSION)",
        "CFBundleLocalizations": languages,
        "UILaunchScreen": {},
        "CADisableMinimumFrameDurationOnPhone": True,
        "UISupportedInterfaceOrientations": [portrait, left, right],
        "UISupportedInterfaceOrientations~ipad": [portrait, down, left, right],
    }
    info.update({k.removeprefix("iosInfo."): json.loads(v) if v.startswith("[") else v for k, v in p.items() if k.startswith("iosInfo.")})
    return {
        "type": "application",
        "platform": "iOS",
        "sources": [
            {"path": "Sources"},
            {"path": f"../apps/{app_id}/ios/Assets.xcassets"},
            {"path": f"generated/{app_id}", "excludes": ["Info.plist"]},
        ],
        "info": {"path": f"generated/{app_id}/Info.plist", "properties": info},
        "settings": {"base": {
            "PRODUCT_NAME": p["name"],
            "PRODUCT_BUNDLE_IDENTIFIER": f"com.sanobld.suite.{app_id}",
            "ASSETCATALOG_COMPILER_APPICON_NAME": "AppIcon",
            "FRAMEWORK_SEARCH_PATHS":
                f"$(SRCROOT)/../apps/{app_id}/build/xcode-frameworks/$(CONFIGURATION)/$(SDK_NAME)",
            "OTHER_LDFLAGS": "$(inherited) -framework SuiteKit",
        }},
        "preBuildScripts": [{
            "name": "Build the Kotlin framework",
            "script": f'cd "$SRCROOT/.."\n./gradlew :apps:{app_id}:embedAndSignAppleFrameworkForXcode\n',
            "basedOnDependencyAnalysis": False,
        }],
    }


def main():
    version = sys.argv[1] if len(sys.argv) > 1 else "0.0.0"
    build = sys.argv[2] if len(sys.argv) > 2 else "1"
    if not re.fullmatch(r"\d+(\.\d+)*", version) or not build.isdigit():
        raise SystemExit("The version must be numbers only (1.2.3), and so must the build number")
    project = {
        "name": "iosApp",
        "options": {"deploymentTarget": {"iOS": "15.0"}, "createIntermediateGroups": True, "developmentLanguage": "en"},
        "settings": {"base": {
            "MARKETING_VERSION": version,
            "CURRENT_PROJECT_VERSION": build,
            "SWIFT_VERSION": "5.0",
            "ENABLE_USER_SCRIPT_SANDBOXING": "NO",
            "GENERATE_INFOPLIST_FILE": "NO",
            "TARGETED_DEVICE_FAMILY": "1,2",
        }},
        "targets": {app_id: target(app_id) for app_id in all_ids()},
        # One scheme per app, named like its folder
        "schemes": {app_id: {"build": {"targets": {app_id: "all"}}} for app_id in all_ids()},
    }
    # JSON is valid YAML
    (OUT / "project.yml").write_text(json.dumps(project, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
