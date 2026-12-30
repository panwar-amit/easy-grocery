"""Makes the picture files of all sizes from the drawings in tools/drawings.

    python3 tools/draw_pictures.py

Change a drawing (SVG), run this, and commit both. It needs only Google Chrome, which draws all of them in one go.
If Chrome is somewhere else, say where in the environment variable CHROME.
"""
import base64
import json
import os
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DRAWINGS = ROOT / "tools/drawings"
CHROME = os.environ.get("CHROME", "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome")

# The sizes that SAP Commerce has a name for: from the small cart to the zoom on a sharp screen
PRODUCT_SIZES = (30, 65, 96, 300, 515, 1200)
# The widths of a tile. A phone shows two in a row, other screens four, and sharp screens need twice the pixels.
TILE_WIDTHS = {"mobile": 400, "tablet": 480, "desktop": 560, "widescreen": 680}

PAGE = """<!doctype html><meta charset="utf-8"><body><script>
const jobs = %s;
(async () => {
  const done = [];
  for (const job of jobs) {
    const picture = new Image();
    picture.src = 'data:image/svg+xml;base64,' + job.svg;
    await picture.decode();
    const canvas = document.createElement('canvas');
    [canvas.width, canvas.height] = [job.width, job.height];
    canvas.getContext('2d').drawImage(picture, 0, 0, job.width, job.height);
    done.push(canvas.toDataURL(job.type, 0.9).split(',')[1]);
  }
  document.body.textContent = 'PICTURES ' + done.join(' ') + ' END';
})();
</script>"""


def sized(drawing: Path, width: int) -> tuple[str, int]:
    """The drawing with the wanted width, so that Chrome draws it sharp instead of scaling a picture of it."""
    head, rest = drawing.read_text(encoding="utf-8").split(">", 1)
    box = head.split('viewBox="0 0 ')[1].split('"')[0].split()
    height = round(width * float(box[1]) / float(box[0]))
    head = " ".join(part for part in head.split(" ") if not part.startswith(("width=", "height=")))
    return base64.b64encode(f'{head} width="{width}" height="{height}">{rest}'.encode()).decode(), height


def all_jobs():
    # Products are PNG: messengers, e-mails and assistants show it, too. SVG and WebP they often do not.
    for drawing in sorted((DRAWINGS / "products").glob("*.svg")):
        for size in PRODUCT_SIZES:
            yield drawing, size, "image/png", ROOT / f"groczypictures/src/main/resources/pictures/{size}Wx{size}H/{drawing.stem}.png"
    # Banners are WebP, much smaller for these wide pictures. Twice the pixels, for sharp screens.
    for folder, extension in (("content", "groczycontent"), ("promotions", "groczypromotions")):
        target = ROOT / extension / "src/main/resources/pictures"
        for drawing in sorted((DRAWINGS / folder).glob("*.svg")):
            if drawing.stem.startswith("Tile"):
                for name, width in TILE_WIDTHS.items():
                    yield drawing, width, "image/webp", target / f"{drawing.stem}-{name}.webp"
            else:
                width = int(drawing.read_text(encoding="utf-8").split('viewBox="0 0 ')[1].split()[0])
                yield drawing, width * 2, "image/webp", target / f"{drawing.stem}.webp"


def main():
    jobs, targets = [], []
    for drawing, width, kind, target in all_jobs():
        svg, height = sized(drawing, width)
        jobs.append({"svg": svg, "width": width, "height": height, "type": kind})
        targets.append(target)
    with tempfile.TemporaryDirectory() as folder:
        page = Path(folder, "page.html")
        page.write_text(PAGE % json.dumps(jobs), encoding="utf-8")
        answer = subprocess.run(
            [CHROME, "--headless=new", "--disable-gpu", "--no-first-run", f"--user-data-dir={folder}/profile",
             "--virtual-time-budget=600000", "--dump-dom", page.as_uri()],
            capture_output=True, text=True, timeout=300, check=True).stdout
    if "PICTURES " not in answer:
        raise SystemExit("Chrome drew nothing. Is each drawing a valid SVG file?")
    pictures = answer.split("PICTURES ")[1].split(" END")[0].split()
    assert len(pictures) == len(targets)
    for target, picture in zip(targets, pictures):
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(base64.b64decode(picture))
    print(f"{len(targets)} pictures, {sum(t.stat().st_size for t in targets) // 1024} KB")


if __name__ == "__main__":
    main()
