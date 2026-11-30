import os
import sys
import json
import re
import subprocess
from pathlib import Path

from version_utils import read_module_version

# Force UTF-8 on Windows terminal
if sys.platform == "win32":
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")

def run_problem_scanner():
    print("====================================================")
    print("[*] XPLOITLAUNCHER DIAGNOSTICS & PROBLEM SCANNER")
    print("====================================================")
    print("[*] Running comprehensive audit on XploitLauncher codebase...\n")

    root_dir = Path(__file__).resolve().parent.parent
    problems = []

    # 1. Check Java Environment
    print("[1/5] Checking Java & Compiler Environment...")
    java_home = os.environ.get("JAVA_HOME", "")
    temurin_path = r"C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot"
    
    if not java_home:
        if os.path.exists(temurin_path):
            os.environ["JAVA_HOME"] = temurin_path
            os.environ["PATH"] = os.path.join(temurin_path, "bin") + os.pathsep + os.environ.get("PATH", "")
            java_home = temurin_path
        else:
            problems.append({
                "category": "Environment",
                "file": "SYSTEM",
                "line": 0,
                "severity": "error",
                "code": "JAVA_HOME_MISSING",
                "message": "JAVA_HOME environment variable is not set and Adoptium JDK 21 was not found."
            })

    if java_home:
        java_exe = os.path.join(java_home, "bin", "java.exe")
        if not os.path.isfile(java_exe):
            problems.append({
                "category": "Environment",
                "file": "JAVA_HOME",
                "line": 0,
                "severity": "error",
                "code": "JAVA_EXE_MISSING",
                "message": f"java.exe not found at {java_exe}"
            })
        else:
            print(f"  [OK] Java Runtime detected: {java_home}")

    # 2. Check Essential Resource Assets & Translations
    print("[2/5] Checking Required Resources & Translations...")
    required_resources = [
        ("launcher/src/main/resources/net/xploitlauncher/lang/lang_en_US.properties", "English translations"),
        ("launcher/src/main/resources/net/xploitlauncher/lang/lang_ru_RU.properties", "Russian translations"),
        ("launcher/src/main/resources/net/xploitlauncher/lang/_contrib.json", "Contributors metadata"),
        ("launcher/src/main/resources/lang/_contrib.json", "Root lang contributors metadata"),
        ("launcher/src/main/resources/net/xploitlauncher/ui/images/logo-tl.png", "Main launcher logo"),
        ("launcher/src/main/resources/net/xploitlauncher/ui/theme/theme.properties", "Theme configuration"),
    ]

    for rel_path, desc in required_resources:
        full_path = root_dir / rel_path
        if not full_path.exists():
            problems.append({
                "category": "Resource",
                "file": rel_path,
                "line": 0,
                "severity": "error",
                "code": "RES_MISSING",
                "message": f"Critical asset missing ({desc}): {rel_path}"
            })
        else:
            size = full_path.stat().st_size
            if size == 0:
                problems.append({
                    "category": "Resource",
                    "file": rel_path,
                    "line": 0,
                    "severity": "error",
                    "code": "RES_EMPTY",
                    "message": f"Asset file is 0 bytes empty: {rel_path}"
                })
            else:
                print(f"  [OK] Found {desc} ({size} bytes)")

    # 3. Check for Old Branding Leftovers
    print("[3/5] Auditing Rebranding Integrity...")
    forbidden_tokens = ["legacylauncher", "LegacyLauncher"]
    brand_violations = 0
    
    # Check key configuration files
    for check_file in [
        "settings.gradle.kts",
        "gradle.properties",
        "launcher/build.gradle.kts",
        "bootstrap/build.gradle.kts"
    ]:
        fpath = root_dir / check_file
        if fpath.exists():
            content = fpath.read_text(encoding="utf-8", errors="ignore")
            for token in forbidden_tokens:
                if token in content:
                    problems.append({
                        "category": "Branding",
                        "file": check_file,
                        "line": 1,
                        "severity": "warning",
                        "code": "OLD_BRAND_TOKEN",
                        "message": f"Found leftover reference '{token}' in {check_file}"
                    })
                    brand_violations += 1

    if brand_violations == 0:
        print("  [OK] Clean branding verified across build configurations.")

    # 4. Check UTF-8 BOM in Source Files
    print("[4/5] Checking Source Encoding & BOM integrity...")
    bom_files = []
    for ext in ("*.java", "*.kt"):
        for src_file in root_dir.rglob(ext):
            if "build" in src_file.parts or ".gradle" in src_file.parts:
                continue
            try:
                with open(src_file, "rb") as f:
                    header = f.read(3)
                    if header == b"\xef\xbb\xbf":
                        bom_files.append(src_file)
            except Exception:
                pass

    if bom_files:
        for bf in bom_files:
            rel = bf.relative_to(root_dir)
            problems.append({
                "category": "Encoding",
                "file": str(rel),
                "line": 1,
                "severity": "error",
                "code": "UTF8_BOM",
                "message": f"File has UTF-8 BOM which breaks javac compilation."
            })
    else:
        print("  [OK] Zero UTF-8 BOM corruption found in source files.")

    # 5. Check Jar & Packaging Build Output
    print("[5/5] Checking Built Artifacts...")
    launcher_version = read_module_version(root_dir / "launcher") or "unknown"
    launcher_jar = root_dir / "launcher" / "build" / "libs" / f"launcher-{launcher_version}.jar"
    bootstrap_version = read_module_version(root_dir / "bootstrap") or "unknown"
    bootstrap_jar = root_dir / "bootstrap" / "build" / "libs" / f"bootstrap-{bootstrap_version}-dev.jar"
    
    if not launcher_jar.exists():
        problems.append({
            "category": "Build",
            "file": f"launcher/build/libs/{launcher_jar.name}",
            "line": 0,
            "severity": "error",
            "code": "JAR_NOT_BUILT",
            "message": "Launcher jar is missing. Must be packaged with resources."
        })
    else:
        print(f"  [OK] {launcher_jar.name} present ({launcher_jar.stat().st_size} bytes)")

    if not bootstrap_jar.exists():
        problems.append({
            "category": "Build",
            "file": f"bootstrap/build/libs/{bootstrap_jar.name}",
            "line": 0,
            "severity": "error",
            "code": "BOOTSTRAP_JAR_NOT_BUILT",
            "message": "Bootstrap dev jar is missing."
        })
    else:
        print(f"  [OK] {bootstrap_jar.name} present ({bootstrap_jar.stat().st_size} bytes)")

    # Results Output
    print(f"\n[+] Total Problems Found: {len(problems)}")
    print("----------------------------------------------------")

    if not problems:
        print("🎉 CLEAN SHEET! Zero issues found. Launcher is ready to run cleanly.")
        print("====================================================")
    else:
        by_file = {}
        for p in problems:
            by_file.setdefault(p["file"], []).append(p)

        for file, errs in by_file.items():
            print(f"\n📄 {file} ({len(errs)} issues)")
            for err in errs[:10]:
                icon = "❌" if err["severity"] == "error" else "⚠️"
                print(f"  {icon} [{err['code']}] {err['message']}")

    # Save JSON report
    report_file = root_dir / "problems_report.json"
    with open(report_file, "w", encoding="utf-8") as f:
        json.dump(problems, f, indent=2)

    print("\n====================================================")
    print(f"💾 Full report saved to: {report_file}")
    print("====================================================")

if __name__ == "__main__":
    run_problem_scanner()
