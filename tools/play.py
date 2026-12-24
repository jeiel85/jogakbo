"""Plays the game by touch on a 1080x2400 phone emulator and keeps screenshots.

python tools/play.py <debug apk> <re-signed release apk> <output folder>
Where the patches lie is read back from the app's own save, so a drag that only looks right does not pass.
"""
import re, subprocess, sys, time
from pathlib import Path

DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3])
PKG = "com.jeiel85.jogakbo.debug"; D = 2.625
OUT.mkdir(parents=True, exist_ok=True)

def adb(*a, raw=False):
    r = subprocess.run(["adb", *a], capture_output=True, check=True).stdout
    return r if raw else r.decode("utf-8", "replace")
def sh(c): return adb("shell", c)
def shot(name): (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True)); print("shot", name, flush=True)
def save(): return sh(f"run-as {PKG} cat shared_prefs/play.xml 2>/dev/null || true")
def sewn(): m = re.search(r'name="log">([^<]*)<', save()); return m[1].split(";") if m and m[1] else []
def number(): m = re.search(r'name="cloth" value="(\d+)"', save()); return int(m[1]) if m else 1
def screen(tries=3):
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml 2>/dev/null; rm -f /data/local/tmp/u.xml")
    # Another app of the emulator that hangs puts its dialog over the game: it is told to wait, and the screen is read again.
    m = re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if not m or not tries: return xml
    x0, y0, x1, y1 = map(int, m.groups()); sh(f"input tap {(x0 + x1) // 2} {(y0 + y1) // 2}"); time.sleep(1)
    return screen(tries - 1)
def drag(a, b, ms=260): sh(f"input swipe {int(a[0])} {int(a[1])} {int(b[0])} {int(b[1])} {ms}"); time.sleep(.5)
def tap(p): sh(f"input tap {int(p[0])} {int(p[1])}"); time.sleep(.7)
def check(ok, what):
    print("ok" if ok else "FAILED", what, flush=True)
    if not ok: shot("failed"); raise SystemExit(what)
BULB = "한 장 놓아 주기"; W = 1080; bar, gap = 60 * D, 20 * D; top, low = 128, 63
def measure(xml):
    """Where things are is taken from the game's own screen: the bars of the emulator are not always there, and then everything lies a little lower."""
    global top, low, H, bulb, again, split, C, OX, OY
    b = re.search(rf'content-desc="{BULB}"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml); t = re.search(r'text="\d+번째 [^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if b and t and abs((int(b[1]) + int(b[3])) / 2 - (W - 40 * D)) < 4:
        low = round(2400 - 30 * D - (int(b[2]) + int(b[4])) / 2); top = round((int(t[2]) + int(t[4])) / 2 - 30 * D)
    H = 2400 - top - low; bulb = (W - 16 * D - 24 * D, 2400 - low - 30 * D); again = (bulb[0] - 48 * D, bulb[1])
    # The same arithmetic as the screen's, for the first cloth: 4 by 4 cells.
    split = bar + (H - 2 * bar) * .6; C = min((W - 2 * gap) / 4, (split - bar - gap / 2) / 4, 110 * D); OX = W / 2 - 2 * C; OY = top + (bar + gap / 2 + split) / 2 - 2 * C
    print("bars", top, low, flush=True)
def start(cloth=None):
    sh(f"am force-stop {PKG}")
    if cloth:
        xml = f'<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><int name="cloth" value="{cloth}" /></map>'
        subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'mkdir -p shared_prefs; cat > shared_prefs/play.xml'"], input=xml.encode(), check=True)
    sh(f"am start -W -n {PKG}/com.jeiel85.jogakbo.ui.MainActivity"); began = time.time()
    while "번째 보자기" not in screen():
        if time.time() - began > 40: check(False, "the game came up")
    time.sleep(1); measure(screen())

adb("install", "-r", DEBUG)
sh("settings put global hide_error_dialogs 1")  # dialogs about other apps of the emulator would cover the game
sh("cmd overlay enable com.android.internal.systemui.navbar.gestural || true"); time.sleep(3)
start()
def cell(x, y): return OX + (x + .5) * C, OY + (y + .5) * C
def slot(k, n):
    cols = n if n <= 4 else (n + 1) // 2 if n <= 10 else (n + 2) // 3; rows = (n + cols - 1) // cols
    y0, y1 = split + gap / 2, H - bar; s = min((W - 2 * gap) / cols, (y1 - y0) / rows)
    return W / 2 - cols * s / 2 + (k % cols + .5) * s, top + (y0 + y1) / 2 - rows * s / 2 + (k // cols + .5) * s
def pull(a, b): drag(a, b, 700); time.sleep(.3)

shot("1-start")
tap(bulb); first = sewn(); n = len(first)
check(n >= 3 and first[0] != "-" and first.count("-") == n - 1, "help sewed the first patch")
hx, hy = map(int, first[0].split(","))
# Which cells the patch covers is found by touch: a tap on it sends it back to the basket, a tap beside it does nothing.
cells = []
for y in range(hy, 4):
    for x in range(hx, 4):
        tap(cell(x, y))
        if sewn()[0] == "-": cells.append((x, y)); tap(bulb)
check(len(cells) >= 2 and sewn() == first, f"a tap sent the sewn patch back, on each of its {len(cells)} cells")
bw = max(x for x, _ in cells) - hx + 1; bh = max(y for _, y in cells) - hy + 1
tap(again); check(set(sewn()) == {"-"}, "all patches went back to the basket")
home = (OX + (hx + bw / 2) * C, OY + (hy + bh / 2) * C + C)  # the patch is held a cell above the finger
pull(slot(0, n), home); check(sewn() == first, "a patch dragged from the basket was sewn where it was dropped")
dx, dy = (1, 0) if hx + bw < 4 else (-1, 0) if hx > 0 else (0, 1) if hy + bh < 4 else (0, -1)
fx, fy = cells[0]
pull(cell(fx, fy), cell(fx + dx, fy + dy)); check(sewn()[0] == f"{hx + dx},{hy + dy}", "a sewn patch was moved one cell by dragging")
pull(cell(fx + dx, fy + dy), slot(0, n)); check(set(sewn()) == {"-"}, "dropped outside the cloth it went back to the basket")
pull(slot(0, n), (OX - C, OY + 2 * C)); check(set(sewn()) == {"-"}, "it is not sewn where it hangs over the edge")
pull(slot(0, n), home); check(sewn() == first, "and it can be sewn again")
shot("2-sewing"); start(); check(sewn() == first, "the patch is still there after a restart")
for _ in range(40):
    if "다음 보자기로" in screen(): break
    tap(bulb)  # never a tap more: the button to the next cloth comes up under the bulb
check("다음 보자기로" in screen(), "the first cloth was finished")
time.sleep(4); shot("3-done")
tap((540, 2400 - low - 24 * D - 28 * D)); time.sleep(1.5); check(number() == 2, "the next cloth came")

for k in (2, 7, 12, 17):
    start(k)
    for _ in range(3): tap(bulb)
    shot(f"cloth-{k:02d}")
while "다음 보자기로" not in screen(): tap(bulb)
time.sleep(4); shot("cloth-17-done")
start(14); tap((W - 8 * D - 24 * D, top + 30 * D)); time.sleep(6); shot("4-album")
for size in ("2400x1080", "1080x420", "420x1080"):  # a phone on its side, and a sliver of a split screen both ways
    sh(f"wm size {size}"); time.sleep(3); start(21); shot(f"size-{size}")
    w, h = map(int, size.split("x"))
    for x, y in ((.3, .6), (.7, .8), (.5, .5)): drag((x * w, y * h), (.3 * w, .4 * h))
sh("wm size reset"); time.sleep(3); start(23)
print(sh(f"monkey -p {PKG} -s 7 --throttle 15 --pct-touch 45 --pct-motion 45 --pct-rotation 5 --pct-syskeys 0 --pct-appswitch 5 --ignore-security-exceptions 3000 2>&1 | tail -3"))
# Other apps on the emulator crash too, so keep every trace but judge only by this game's.
crashes = adb("logcat", "-b", "crash", "-d"); (OUT / "crashes.txt").write_text(crashes, "utf-8")
check(f"Process: {PKG}" not in crashes and f">>> {PKG} <<<" not in crashes, "the game never crashed"); print(adb("logcat", "-d", "-s", "Jogakbo:W")[-300:])
adb("install", "-r", RELEASE); sh("am start -W -n com.jeiel85.jogakbo/.ui.MainActivity"); time.sleep(4)
check("com.jeiel85.jogakbo/" in sh("dumpsys activity activities | grep topResumed"), "the shrunk release build runs"); shot("5-release")
