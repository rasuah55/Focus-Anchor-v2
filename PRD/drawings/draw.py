"""Turns screens.html into pictures: <id>.png per phone (720 x 1560) and sheet-N.png.
Run: python draw.py   (needs Microsoft Edge and Pillow; one hidden browser at a time)."""
import os, re, shutil, subprocess, tempfile, time, pathlib
from PIL import Image, ImageDraw, ImageFont

HERE = pathlib.Path(__file__).resolve().parent
EDGE = next(p for p in (r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
                        r"C:\Program Files\Microsoft\Edge\Application\msedge.exe") if os.path.exists(p))
GROUPS = [
    "today-morning today-timer today-first-day today-something-else today-back today-back-end today-question today-no-money today-low-money today-offline",
    "digest digest-plain digest-card-open digest-section-open digest-end digests-older",
    "tasks task-open task-smaller task-slipping",
    "projects projects-asleep projects-empty project-two-days project-five-months project-five-months-end project-more project-sleep-question goal",
    "following following-empty topic topic-plan follow-typed follow-new topic-new source newsletter-signup opportunities opportunity-open",
    "notes notes-ideas note note-unsure note-where note-where-all note-more notes-import idea-open",
    "box-typing box-photo box-search box-answer box-command share",
    "status status-trouble settings-money settings-alone log profile likes",
    "first-1 first-2 first-3 first-4 first-5 first-6 first-7 restore",
    "notifications desktop",
    "study habits-on-today",
    "today-large today-dark digest-dark project-five-months-dark status-dark",
]
W, H = 360, 780
WIDE = {"desktop": (940, 620)}


def shoot(url, out, width, height, profile):
    p = subprocess.Popen([EDGE, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--no-first-run",
                          "--disable-extensions", "--force-device-scale-factor=2", f"--user-data-dir={profile}",
                          f"--window-size={width},{height}", f"--screenshot={out}", url],
                         stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    p.wait(timeout=90)
    # Edge's first process may leave at once while its children still work: wait for the picture and for them.
    end, size = time.time() + 90, -1
    while time.time() < end:
        now = os.path.getsize(out) if os.path.exists(out) else -1
        if now > 0 and now == size and not ours(profile):
            return
        size = now
        time.sleep(1)
    for pid in ours(profile):  # only the processes started with our own profile folder
        subprocess.run(["taskkill", "/PID", pid, "/T", "/F"], capture_output=True)
    if not os.path.exists(out):
        raise SystemExit("Edge made no picture: " + url)


def ours(profile):
    """Process ids of the Edge processes that use our own profile folder."""
    ask = ("Get-CimInstance Win32_Process -Filter \"Name='msedge.exe'\" | "
           f"Where-Object {{ $_.CommandLine -like '*{profile.parent.name}*' }} | ForEach-Object ProcessId")
    return subprocess.run(["powershell", "-NoProfile", "-Command", ask], capture_output=True, text=True).stdout.split()


def main():
    page = (HERE / "screens.html").read_text(encoding="utf-8")
    titles = dict(re.findall(r'id="([^"]+)" data-title="([^"]*)"', page))
    wanted = " ".join(GROUPS).split()
    missing = set(wanted) ^ set(titles)
    if missing:
        raise SystemExit(f"screens and groups differ: {missing}")
    tmp = pathlib.Path(tempfile.mkdtemp(prefix="drawings-"))
    base = (HERE / "screens.html").as_uri()
    try:
        normal = [i for i in wanted if i not in WIDE]
        for n in range(0, len(normal), 8):  # 4 across, 2 down, then cut
            ids, shot = normal[n:n + 8], str(tmp / f"b{n}.png")
            shoot(f"{base}?ids={','.join(ids)}", shot, W * 4, H * 2 + 200, tmp / "profile")
            im = Image.open(shot).convert("RGB")
            for k, i in enumerate(ids):
                x, y = (k % 4) * W * 2, (k // 4) * H * 2
                im.crop((x, y, x + W * 2, y + H * 2)).save(HERE / f"{i}.png", optimize=True)
        for i, (w, h) in WIDE.items():
            shot = str(tmp / f"{i}.png")
            shoot(f"{base}?ids={i}", shot, w, h + 200, tmp / "profile")
            Image.open(shot).convert("RGB").crop((0, 0, w * 2, h * 2)).save(HERE / f"{i}.png", optimize=True)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    sheets(titles)


def sheets(titles):
    for old in HERE.glob("sheet-*.png"):
        old.unlink()
    font = ImageFont.truetype(r"C:\Windows\Fonts\segoeui.ttf", 22)
    cw, ch, gap, number = 450, 975, 20, 0
    for group in GROUPS:
        ids = group.split()
        for n in range(0, len(ids), 4):
            number += 1
            row = ids[n:n + 4]
            sheet = Image.new("RGB", (4 * cw + 5 * gap, ch + 60 + gap), (128, 128, 128))
            d = ImageDraw.Draw(sheet)
            for k, i in enumerate(row):
                im = Image.open(HERE / f"{i}.png")
                im.thumbnail((cw, ch), Image.LANCZOS)
                x = gap + k * (cw + gap)
                sheet.paste(im, (x, gap))
                label = f"{i}: {titles[i]}"
                while d.textlength(label, font=font) > cw:
                    label = label[:-2] + "…"
                d.text((x, gap + ch + 8), label, font=font, fill=(255, 255, 255))
            sheet.save(HERE / f"sheet-{number}.png", optimize=True)
    print(len(titles), "pictures,", number, "sheets")


if __name__ == "__main__":
    main()
