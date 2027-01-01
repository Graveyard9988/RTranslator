"""Drive the packaged handoff on the AOSP emulator with Android's UIAutomator."""
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=30)


def screen(label, target):
    for _ in range(5):
        adb("shell", "uiautomator", "dump", "/sdcard/probe.xml")
        data = adb("exec-out", "cat", "/sdcard/probe.xml")
        root = ET.fromstring(data)
        nodes = list(root.iter("node"))
        if any(target.casefold() in n.get("text", "").casefold() for n in nodes):
            Path("evidence", label + ".xml").write_bytes(data)
            Path("evidence", label + ".png").write_bytes(adb("exec-out", "screencap", "-p"))
            return nodes
        time.sleep(0.25)
    raise RuntimeError((label, [n.get("text") for n in nodes]))


def tap(nodes, button):
    node, = [n for n in nodes if n.get("resource-id") == "android:id/button" + str(button)]
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", str((x1+x2)//2), str((y1+y2)//2))


for case in ["cancel", "missing", "blocked", "success"]:
    adb("shell", "am", "force-stop", "org.example.localecheck")
    adb("logcat", "-c")
    adb("shell", "am", "start", "-W", "-n", "org.example.localecheck/.Handoff", "--es", "scenario", case)
    try:
        prompt = screen(case, "Google Translate")
        tap(prompt, 2 if case == "cancel" else 1)
        if case in ("missing", "blocked"):
            store = screen(case + "-store", "Google Play")
            tap(store, 2 if case == "missing" else 1)
        elif case == "success":
            screen("receiver", "Local stand-in")
            adb("shell", "input", "keyevent", "KEYCODE_BACK")
        screen(case + "-after", "Probe " + case)
    finally:
        log = adb("logcat", "-d", "-s", "Handoff:I", "AndroidRuntime:E").decode().replace("Handoff :", "Handoff:")
        print(log, flush=True)
        Path("evidence", case + ".log").write_text(log)
    assert "FAILED" not in log and "FATAL EXCEPTION" not in log
    assert "confirm " + case in log
    assert log.count("Handoff: attempt") == int(case != "cancel")
    assert log.count("Handoff: listing") == int(case == "blocked")
    assert log.count("Handoff: pause") == int(case == "success")
    if case == "success":
        assert "returned 1" in log
    print(case, "OK", flush=True)
