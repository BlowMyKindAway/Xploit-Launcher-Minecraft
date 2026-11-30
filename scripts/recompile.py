import subprocess
import os
import glob
import sys

from version_utils import PROJECT_ROOT, read_module_version

# Fail fast if the version is missing: the jar path would otherwise silently
# become "launcher-None.jar".
launcher_version = read_module_version(PROJECT_ROOT / "launcher")
if not launcher_version:
    sys.exit(f"[!] No version=... found in {PROJECT_ROOT / 'launcher' / 'gradle.properties'}")

JAVA_HOME = r"C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot"
JAVAC = os.path.join(JAVA_HOME, "bin", "javac.exe")
JAR_EXE = os.path.join(JAVA_HOME, "bin", "jar.exe")

with open("run_classpath.txt", "r", encoding="utf-8") as f:
    run_cp = f.read().strip()

lombok_jars = glob.glob(r"C:\Users\Test\.gradle\**\*org.projectlombok\lombok\*\*.jar", recursive=True)
if not lombok_jars:
    lombok_jars = glob.glob(r"C:\Users\Test\.gradle\**\*lombok-1*.jar", recursive=True)

lombok = lombok_jars[0] if lombok_jars else ""
print(f"[*] Using Lombok: {lombok}")

launcher_lib_jars = glob.glob(r"bootstrap\build\launcherLibs\**\*.jar", recursive=True)
launcher_libs_cp = ";".join(launcher_lib_jars)

classpath = f"launcher\\build\\classes\\java\\main;{lombok};{launcher_libs_cp};{run_cp}"

files_to_compile = [
    r"launcher\src\main\java\net\xploitlauncher\discord\DiscordRPC.java",
    r"launcher\src\main\java\net\xploitlauncher\XploitLauncher.java",
    r"launcher\src\main\java\net\xploitlauncher\ui\listener\MinecraftUIListener.java",
    r"launcher\src\main\java\net\xploitlauncher\ui\XploitLauncherFrame.java",
    r"launcher\src\main\java\net\xploitlauncher\ui\center\CenterPanel.java",
    r"launcher\src\main\java\net\xploitlauncher\ui\background\BackgroundManager.java"
]

print("[*] Compiling modified Java files...")
cmd = [
    JAVAC,
    "-encoding", "UTF-8",
    "-processorpath", lombok,
    "-cp", classpath,
    "-d", r"launcher\build\classes\java\main"
] + files_to_compile

res = subprocess.run(cmd)
if res.returncode != 0:
    print(f"[!] Compilation failed with code {res.returncode}")
    sys.exit(res.returncode)
print("[OK] Compilation succeeded!")

# Update the launcher jar (version resolved above from launcher/gradle.properties)
jar_path = str(PROJECT_ROOT / "launcher" / "build" / "libs" / f"launcher-{launcher_version}.jar")
print(f"[*] Updating {jar_path} with new classes and resources...")

# Update classes
subprocess.run([JAR_EXE, "uf", jar_path, "-C", r"launcher\build\classes\java\main", "net/xploitlauncher/discord"])
subprocess.run([JAR_EXE, "uf", jar_path, "-C", r"launcher\build\classes\java\main", "net/xploitlauncher/XploitLauncher.class"])
subprocess.run([JAR_EXE, "uf", jar_path, "-C", r"launcher\build\classes\java\main", "net/xploitlauncher/ui/listener"])
subprocess.run([JAR_EXE, "uf", jar_path, "-C", r"launcher\build\classes\java\main", "net/xploitlauncher/ui/XploitLauncherFrame.class"])
subprocess.run([JAR_EXE, "uf", jar_path, "-C", r"launcher\build\classes\java\main", "net/xploitlauncher/ui/center"])
subprocess.run([JAR_EXE, "uf", jar_path, "-C", r"launcher\build\classes\java\main", "net/xploitlauncher/ui/background"])

# Update about.html
subprocess.run([JAR_EXE, "uf", jar_path, "-C", r"launcher\build\resources\main", "net/xploitlauncher/ui/settings/about.html"])

# Update new logo icon
subprocess.run([JAR_EXE, "uf", jar_path, "-C", r"launcher\build\resources\main", "net/xploitlauncher/ui/images/logo-tl.png"])

# Update background fallback frames
for fname in ["plains.jpg", "plains4K.jpg", "plains-dark.jpg", "plains4K-dark.jpg"]:
    subprocess.run([JAR_EXE, "uf", jar_path, "-C", r"launcher\build\resources\main", f"net/xploitlauncher/ui/background/{fname}"])

print("[+] All components packaged into launcher jar successfully!")
