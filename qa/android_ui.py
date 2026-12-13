"""UI Automator smoke-test helper for the disposable Product 33 emulator only."""
from datetime import datetime, timezone
import os
from pathlib import Path
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

SERIAL = os.environ.get("P33_ANDROID_SERIAL", "emulator-5560")
if os.environ.get("P33_ANDROID_ISOLATED") != "1" or SERIAL != "emulator-5560":
    raise SystemExit("Use the isolated audit emulator with P33_ANDROID_ISOLATED=1")
ADB = Path(os.environ["LOCALAPPDATA"]) / "Android/Sdk/platform-tools/adb.exe"
ROOT = Path(__file__).resolve().parent


def adb(*args):
    result = subprocess.run([str(ADB), "-s", SERIAL, *args], capture_output=True, timeout=30, check=True)
    return result.stdout


def tree():
    adb("shell", "uiautomator", "dump", "--compressed", "/sdcard/p33-window.xml")
    data = adb("exec-out", "cat", "/sdcard/p33-window.xml")
    (ROOT / "runtime/android-window.xml").write_bytes(data)
    return ET.fromstring(data)


def label(node):
    return node.get("text") or node.get("content-desc") or node.get("hint") or ""


def tap(text):
    nodes = [node for node in tree().iter("node") if node.get("enabled") == "true" and text in label(node)]
    exact = [node for node in nodes if label(node) == text]
    nodes = exact or nodes
    if not nodes:
        raise AssertionError(f"UI label absent: {text}")
    clickable = [node for node in nodes if node.get("clickable") == "true"]
    node = (clickable or nodes)[0]
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    print("Tapped", text)


def screenshot(name):
    path = (ROOT / "evidence" / name).resolve()
    if not path.is_relative_to((ROOT / "evidence").resolve()) or path.suffix != ".png":
        raise ValueError("Screenshot must be a PNG inside qa/evidence")
    path.write_bytes(adb("exec-out", "screencap", "-p"))
    print("Screenshot", path.name)


def main():
    action = sys.argv[1]
    if action == "labels":
        for node in tree().iter("node"):
            if label(node):
                print(repr(label(node)), node.get("bounds"))
    elif action == "tap":
        tap(sys.argv[2])
    elif action == "assert":
        for attempt in range(3):
            if any(sys.argv[2] in label(node) for node in tree().iter("node")):
                print("PASS visible:", sys.argv[2])
                return
            time.sleep(1)
        raise AssertionError("UI label absent: " + sys.argv[2])
    elif action == "tap-point":
        x, y = map(int, sys.argv[2:4])
        if not (0 <= x < 1080 and 0 <= y < 2424):
            raise ValueError("Point outside the documented Pixel QA display")
        adb("shell", "input", "tap", str(x), str(y))
    elif action == "fill":
        hint, value = sys.argv[2:4]
        if not re.fullmatch(r"[A-Za-z0-9 ._-]+", value):
            raise ValueError("Only safe ASCII fixture text is accepted by adb input")
        nodes = [node for node in tree().iter("node") if node.get("class") == "android.widget.EditText" and node.get("hint") == hint]
        if not nodes:
            raise AssertionError("Field absent: " + hint)
        node = nodes[0]
        if node.get("text"):
            if node.get("text") == value:
                return
            raise AssertionError("Refusing to replace a populated field")
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
        adb("shell", "input", "tap", str((x1+x2)//2), str((y1+y2)//2))
        adb("shell", "input", "text", value.replace(" ", "%s"))
        time.sleep(.3)
        adb("shell", "input", "keyevent", "4")
        print("Filled synthetic field:", hint)
    elif action == "back":
        adb("shell", "input", "keyevent", "4")
    elif action == "scroll":
        adb("shell", "input", "swipe", "1050", "1900", "1050", "600", "300")
    elif action == "screenshot":
        screenshot(sys.argv[2])
    else:
        raise ValueError("Unknown action")


if __name__ == "__main__":
    try:
        main()
    except Exception:
        with (ROOT / "evidence/android-ui-actions.txt").open("a", encoding="utf-8") as log:
            log.write(datetime.now(timezone.utc).isoformat() + " FAIL " + repr(sys.argv[1:]) + "\n")
        raise
    else:
        with (ROOT / "evidence/android-ui-actions.txt").open("a", encoding="utf-8") as log:
            log.write(datetime.now(timezone.utc).isoformat() + " PASS " + repr(sys.argv[1:]) + "\n")
