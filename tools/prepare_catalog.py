"""Prepare an untracked Deckodex snapshot and thumbnails for local Android builds.

Requires Python 3.10+ and ffmpeg on PATH. This is not permission to redistribute
the publisher's materials. See README before building a public release.
"""
import argparse
import concurrent.futures
import json
import re
import shutil
import subprocess
import time
import urllib.request
from pathlib import Path

API = "https://deckodex.com/api/v1/cyberpunk/cards"
IMAGE = re.compile(r"https://img\.deckodex\.com/([A-Za-z0-9_-]+\.webp)")
ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "local-assets/private/collection"


def fetch(url, limit):
    for attempt in range(3):
        try:
            request = urllib.request.Request(url, headers={"User-Agent": "TCGCompanion/1.0 (local catalog builder)"})
            with urllib.request.urlopen(request, timeout=30) as response:
                if response.url != url:
                    raise ValueError(f"Unexpected redirect from {url}")
                data = response.read(limit + 1)
                if not 0 < len(data) <= limit:
                    raise ValueError(f"Invalid size for {url}")
                return data
        except OSError:
            if attempt == 2:
                raise
            time.sleep(2 ** attempt)


def thumbnail(url):
    name = IMAGE.fullmatch(url).group(1)
    target = OUT / "card-images" / name
    if target.is_file() and target.stat().st_size:
        return
    try:
        data = fetch(url, 8_000_000)
        if data[:4] != b"RIFF" or data[8:12] != b"WEBP":
            raise ValueError("Invalid WebP")
        # ffmpeg can reject a compressed ALPH plane. Android's card grid only
        # needs the opaque VP8 image. Walk padded RIFF chunks, never byte-search.
        if data[12:16] == b"VP8X" and data[20] == 16:
            offset = 30
            while offset + 8 <= len(data):
                size = int.from_bytes(data[offset+4:offset+8], "little")
                end = offset + 8 + size + size % 2
                if data[offset:offset+4] == b"VP8 ":
                    body = data[offset:end]
                    data = b"RIFF" + (len(body) + 4).to_bytes(4, "little") + b"WEBP" + body
                    break
                offset = end
        thumb = subprocess.run(
            ["ffmpeg", "-v", "error", "-f", "webp_pipe", "-i", "pipe:0",
             "-frames:v", "1", "-vf", "scale=256:384:force_original_aspect_ratio=decrease",
             "-c:v", "libwebp", "-quality", "84", "-f", "webp", "pipe:1"],
            input=data, capture_output=True, timeout=20, check=True,
        ).stdout
        if thumb[8:12] != b"WEBP":
            raise ValueError("Invalid thumbnail")
        tmp = target.with_suffix(".tmp")
        tmp.write_bytes(thumb)
        tmp.replace(target)
    except (OSError, ValueError, subprocess.SubprocessError) as error:
        print(f"{name}: {getattr(error, 'stderr', None) or error}", flush=True)
        return name


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--snapshot", type=Path, help="Local response from " + API)
    args = parser.parse_args()
    if not shutil.which("ffmpeg"):
        parser.error("Install ffmpeg with libwebp support")
    data = args.snapshot.read_bytes() if args.snapshot else fetch(API, 8_000_000)
    api = json.loads(data)
    if api["game"] != "cyberpunk" or api["version"] != "v1" or not api["count"] == len(api["cards"]) > 0:
        raise ValueError("Invalid Deckodex response")
    prints = [p for c in api["cards"] for p in c["prints"]]
    urls = sorted({p["imageUrl"] for p in prints})
    if not urls or not all(IMAGE.fullmatch(url) for url in urls):
        raise ValueError("Unexpected image URL")
    print(f"{api['count']} cards / {len(prints)} editions / {len(urls)} images", flush=True)
    (OUT / "card-images").mkdir(parents=True, exist_ok=True)
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        failures = list(filter(None, pool.map(thumbnail, urls)))
    if failures:
        raise SystemExit(f"{len(failures)} missing thumbnail(s). Rerun to retry.")
    tmp = OUT / "catalog.tmp"
    tmp.write_bytes(data)
    tmp.replace(OUT / "catalog.json")
    print("Private catalog ready:", OUT)


if __name__ == "__main__":
    main()
