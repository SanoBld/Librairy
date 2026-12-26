"""Temporary end to end check of "save every app" / "restore every app" on an emulator."""
import os, re, subprocess, sys, time, wave, xml.etree.ElementTree as ET

APPS = ["library", "clock", "recorder"]
PKG = {a: f"com.sanobld.suite.{a}" for a in APPS}
os.makedirs("e2e-out", exist_ok=True)
shot = 0


def adb(*args, check=True):
    return subprocess.run(["adb", *args], capture_output=True, text=True, check=check).stdout


def nodes():
    for _ in range(5):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
        xml = adb("shell", "cat", "/sdcard/ui.xml", check=False)
        try:
            return list(ET.fromstring(xml).iter("node"))
        except ET.ParseError:
            time.sleep(1)
    return []


def snap(name):
    global shot
    shot += 1
    with open(f"e2e-out/{shot:02d}-{name}.png", "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)


def texts():
    return [t for n in nodes() for t in (n.get("text"), n.get("content-desc")) if t]


def wait(pattern, timeout=40):
    end = time.time() + timeout
    while time.time() < end:
        for n in nodes():
            for value in (n.get("text"), n.get("content-desc")):
                if value and re.fullmatch(pattern, value, re.S | re.I):
                    return n, value
        time.sleep(1)
    snap("missing")
    print("on screen:", texts())
    print(adb("logcat", "-d", "-s", "AndroidRuntime:E", "SuiteBackup", "ActivityTaskManager", check=False)[-9000:])
    print(adb("shell", "cmd", "package", "query-activities", "--brief", "-a", "com.sanobld.suite.action.BACKUP", check=False))
    sys.exit(f"not found: {pattern}")


def tap(pattern, timeout=40):
    node, value = wait(pattern, timeout)
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    print("tapped", value)
    time.sleep(1.5)


def files(app):
    return f"/data/data/{PKG[app]}/files"


def start(app):
    adb("shell", "monkey", "-p", PKG[app], "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(6)


def put(app, relative, local):
    target = f"{files(app)}/{relative}"
    owner = adb("shell", "stat", "-c", "%U", f"/data/data/{PKG[app]}").strip()
    adb("shell", "mkdir", "-p", os.path.dirname(target))
    adb("push", local, target)
    adb("shell", "chown", "-R", f"{owner}:{owner}", files(app))
    adb("shell", "restorecon", "-R", files(app))


adb("root")
time.sleep(3)
for app, name in [("library", "Librairy"), ("clock", "Horloge"), ("recorder", "Dictaphone")]:
    adb("install", "-r", f"dist/{name}.apk")
for app in APPS:
    start(app)
    adb("shell", "am", "force-stop", PKG[app])

with wave.open("1.wav", "wb") as w:
    w.setnchannels(1); w.setsampwidth(2); w.setframerate(16000); w.writeframes(os.urandom(64000))
put("recorder", "recordings/1700000000000-abcd.wav", "1.wav")
open("tone.ogg", "wb").write(os.urandom(2000))
put("clock", "sounds/mine.ogg", "tone.ogg")


def md5(app, relative):
    return adb("shell", "md5sum", f"{files(app)}/{relative}", check=False).split()[:1]


before = [md5("recorder", "recordings/1700000000000-abcd.wav"), md5("clock", "sounds/mine.ogg")]

# Save
start("library")
tap("Save everything|Tout sauvegarder")
snap("page")
tap("Save every app")
for i in range(2):
    wait(".*wants to copy.*")
    snap(f"ask-save-{i}")
    tap("Allow")
    time.sleep(2)
wait("SAVE", 60)
snap("chooser")
tap("SAVE")
wait("Saved:.*", 60)
snap("saved")
print([t for t in texts() if "Saved" in t])
tap("OK")
backup = adb("shell", "ls", "/sdcard/Download").split()
print(backup)
name = [b for b in backup if b.startswith("librairy-")][0]
assert adb("shell", "ls", f"/data/data/{PKG['library']}/cache/backup", check=False).strip() == "", "parts left in cache"

# Lose everything, as after a reinstall
for app in APPS:
    adb("uninstall", PKG[app])
for app_name in ["Librairy", "Horloge", "Dictaphone"]:
    adb("install", f"dist/{app_name}.apk")
assert not md5("recorder", "recordings/1700000000000-abcd.wav")

start("library")
tap("Save everything|Tout sauvegarder")
tap("Restore every app")
tap("Choose the file")
tap(re.escape(name), 60)
for i in range(2):
    wait(".*wants to replace.*")
    snap(f"ask-restore-{i}")
    tap("Allow")
    time.sleep(3)
wait("Restored:.*", 60)
snap("restored")
print([t for t in texts() if "Restored" in t])
tap("OK")
time.sleep(3)
after = [md5("recorder", "recordings/1700000000000-abcd.wav"), md5("clock", "sounds/mine.ogg")]
assert before == after, (before, after)
assert not adb("shell", "pidof", PKG["clock"], check=False).strip(), "the restored app should have closed itself"
start("recorder")
snap("recorder-after")

# One app alone, from its own settings
# Nothing but the Librairy app may ask: a request from elsewhere is closed without a question
adb("shell", "am", "start", "-a", "com.sanobld.suite.action.BACKUP", "-p", PKG["clock"], "-d", "content://com.sanobld.suite.library.suiteupdates/backup/x", check=False)
time.sleep(3)
assert not [t for t in texts() if "wants to" in t]
print("ALL GOOD")
