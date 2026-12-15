"""Download only the selected CC0 photos; no launcher networking.
Requires Python 3 and Pillow, Internet access on development machine.
Original works by Shlumble, Wikimedia Commons, CC0. See WINDOW_V05.md.
"""
from pathlib import Path
from urllib.request import Request, urlopen
from io import BytesIO
from PIL import Image, ImageOps
from tempfile import NamedTemporaryFile

ROOT = Path(__file__).resolve().parent / "assets"
PHOTOS = {
    "window-0.webp": "https://upload.wikimedia.org/wikipedia/commons/1/11/Mottistone_Common_panorama.jpg",
    "window-1.webp": "https://thumb.wikimedia.org/wikipedia/commons/thumb/6/6f/Field_at_Newtown%2C_IW_%283%29.jpg/1280px-Field_at_Newtown%2C_IW_%283%29.jpg",
    "window-2.webp": "https://thumb.wikimedia.org/wikipedia/commons/thumb/9/9d/Looking_down_Skinners_Hill.jpg/1280px-Looking_down_Skinners_Hill.jpg",
}
LIMIT = 12 * 1024 * 1024
for name, url in PHOTOS.items():
    request = Request(url, headers={"User-Agent": "TheLongestPipe/0.5 development photo import (CC0 assets)"})
    with urlopen(request, timeout=45) as response:
        if not response.headers.get_content_type().startswith("image/"):
            raise ValueError("Not an image: " + url)
        data = response.read(LIMIT + 1)
    if len(data) > LIMIT:
        raise ValueError("Source too large: " + url)
    with Image.open(BytesIO(data)) as src:
        src.verify()
    with Image.open(BytesIO(data)) as src:
        photo = ImageOps.exif_transpose(src).convert("RGB")
        photo.thumbnail((2400, 1800), Image.Resampling.LANCZOS)
        if min(photo.size) < 400:
            raise ValueError("Insufficient source resolution: " + url)
        with NamedTemporaryFile(dir=ROOT, suffix=".webp", delete=False) as f:
            tmp = Path(f.name)
        try:
            photo.save(tmp, "WEBP", quality=86, method=6)
            tmp.replace(ROOT / name)
        finally:
            tmp.unlink(missing_ok=True)
        print(name, photo.size, (ROOT / name).stat().st_size)
