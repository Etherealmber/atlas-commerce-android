#!/usr/bin/env python3
"""Build a self-contained HTML gallery from Android UIAutomator screenshots."""

from __future__ import annotations

import argparse
import html
import json
import struct
import sys
from pathlib import Path


def png_dimensions(path: Path) -> tuple[int, int] | None:
    try:
        with path.open("rb") as image:
            header = image.read(24)
        if header[:8] != b"\x89PNG\r\n\x1a\n":
            return None
        return struct.unpack(">II", header[16:24])
    except OSError:
        return None


def read_screenshots(directory: Path) -> list[dict[str, str]]:
    entries: list[dict[str, str]] = []
    for manifest_path in sorted(directory.rglob("capture-manifest.json")):
        capture_directory = manifest_path.parent
        try:
            manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
            for item in manifest.get("screenshots", []):
                file_name = str(item.get("file", ""))
                if Path(file_name).name != file_name or not file_name.lower().endswith(".png"):
                    continue
                image = capture_directory / file_name
                if image.is_file():
                    entries.append(
                        {
                            "file": image.relative_to(directory).as_posix(),
                            "title": str(item.get("title") or Path(file_name).stem.replace("-", " ").title()),
                            "section": str(item.get("section") or "Android app"),
                        }
                    )
        except (OSError, json.JSONDecodeError, TypeError, AttributeError) as error:
            print(f"Warning: could not read {manifest_path.name}: {error}", file=sys.stderr)

    listed = {entry["file"] for entry in entries}
    for image in sorted(directory.rglob("*.png")):
        relative_file = image.relative_to(directory).as_posix()
        if relative_file not in listed:
            entries.append(
                {
                    "file": relative_file,
                    "title": image.stem.replace("-", " ").title(),
                    "section": "Android app",
                }
            )
    return entries


def build_gallery(directory: Path) -> Path:
    screenshots = read_screenshots(directory)
    if not screenshots:
        raise SystemExit(f"No PNG screenshots found in {directory}")

    cards: list[str] = []
    for entry in screenshots:
        file_name = html.escape(entry["file"], quote=True)
        title = html.escape(entry["title"])
        section = html.escape(entry["section"])
        dimensions = png_dimensions(directory / entry["file"])
        size_text = f"{dimensions[0]} × {dimensions[1]} px" if dimensions else "PNG screenshot"
        cards.append(
            "\n".join(
                [
                    f'<figure class="shot" data-section="{section}">',
                    f'  <a href="{file_name}" target="_blank" rel="noopener" aria-label="Open {title} full size">',
                    f'    <img src="{file_name}" alt="{title}" loading="lazy">',
                    "  </a>",
                    '  <figcaption>',
                    f'    <strong>{title}</strong>',
                    f'    <span>{section} · {size_text}</span>',
                    "  </figcaption>",
                    "</figure>",
                ]
            )
        )

    page = """<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Atlas Commerce · Android visual review</title>
  <style>
    :root { color-scheme: light dark; font-family: ui-sans-serif, system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif; }
    * { box-sizing: border-box; }
    body { margin: 0; background: #f4f4f5; color: #18181b; }
    header { position: sticky; top: 0; z-index: 2; padding: 22px clamp(18px, 4vw, 52px); background: rgba(255,255,255,.94); border-bottom: 1px solid #e4e4e7; backdrop-filter: blur(16px); }
    h1 { margin: 0; font-size: clamp(1.25rem, 2.5vw, 1.8rem); letter-spacing: -.03em; }
    header p { margin: 7px 0 0; color: #52525b; font-size: .95rem; }
    main { width: min(1500px, 100%); margin: 0 auto; padding: 24px clamp(14px, 3vw, 40px) 54px; }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 290px), 1fr)); gap: 18px; align-items: start; }
    figure { margin: 0; }
    .shot { overflow: hidden; border: 1px solid #dedee2; border-radius: 18px; background: #fff; box-shadow: 0 6px 20px rgba(24,24,27,.07); }
    .shot a { display: block; background: #e4e4e7; line-height: 0; }
    .shot img { display: block; width: 100%; height: auto; max-height: 760px; object-fit: contain; object-position: top; }
    figcaption { display: grid; gap: 4px; padding: 12px 14px 14px; }
    figcaption strong { font-size: .98rem; }
    figcaption span { color: #71717a; font-size: .82rem; }
    @media (prefers-color-scheme: dark) {
      body { background: #111114; color: #f4f4f5; }
      header { background: rgba(24,24,27,.94); border-color: #3f3f46; }
      header p, figcaption span { color: #a1a1aa; }
      .shot { background: #1c1c20; border-color: #3f3f46; box-shadow: 0 6px 22px rgba(0,0,0,.22); }
      .shot a { background: #27272a; }
    }
  </style>
</head>
<body>
  <header>
    <h1>Atlas Commerce · Android visual review</h1>
    <p>__COUNT__ screens captured from clean emulator runs. Device layouts are labeled on each card; select any image to open it full size.</p>
  </header>
  <main><section class="grid" aria-label="Captured Android screens">
__CARDS__
  </section></main>
</body>
</html>
""".replace("__COUNT__", str(len(screenshots))).replace("__CARDS__", "\n".join(cards))

    output = directory / "index.html"
    output.write_text(page, encoding="utf-8")
    print(f"Built {output} with {len(screenshots)} screenshots")
    return output


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("screenshots", type=Path, help="Directory containing PNG files and an optional capture manifest")
    args = parser.parse_args()
    build_gallery(args.screenshots)


if __name__ == "__main__":
    main()
