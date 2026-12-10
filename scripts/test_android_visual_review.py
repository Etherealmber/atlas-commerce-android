import json
import struct
import tempfile
import unittest
from pathlib import Path

from build_android_visual_review import build_gallery, read_screenshots


def write_png(path: Path, width: int = 1280, height: int = 800) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + bytes(8) + struct.pack(">II", width, height))


class AndroidVisualReviewGalleryTest(unittest.TestCase):
    def test_gallery_combines_phone_and_tablet_profile_subdirectories(self):
        with tempfile.TemporaryDirectory() as temporary_directory:
            root = Path(temporary_directory)
            for profile, title in (("phone", "Phone · Home"), ("tablet", "Tablet · Home")):
                profile_directory = root / profile
                write_png(profile_directory / "home.png")
                (profile_directory / "capture-manifest.json").write_text(
                    json.dumps(
                        {
                            "profile": profile,
                            "screenshots": [
                                {"file": "home.png", "title": title, "section": f"{profile.title()} · Main navigation"}
                            ],
                        }
                    ),
                    encoding="utf-8",
                )

            entries = read_screenshots(root)
            self.assertEqual(["phone/home.png", "tablet/home.png"], [entry["file"] for entry in entries])

            gallery = build_gallery(root).read_text(encoding="utf-8")
            self.assertIn('src="phone/home.png"', gallery)
            self.assertIn('src="tablet/home.png"', gallery)
            self.assertIn("Phone · Home", gallery)
            self.assertIn("Tablet · Home", gallery)
            self.assertIn("2 screens captured", gallery)

    def test_gallery_keeps_existing_flat_capture_layout(self):
        with tempfile.TemporaryDirectory() as temporary_directory:
            root = Path(temporary_directory)
            write_png(root / "home.png", width=411, height=915)
            (root / "capture-manifest.json").write_text(
                json.dumps({"screenshots": [{"file": "home.png", "title": "Home", "section": "Main navigation"}]}),
                encoding="utf-8",
            )

            entries = read_screenshots(root)

            self.assertEqual([{"file": "home.png", "title": "Home", "section": "Main navigation"}], entries)
            self.assertIn("411 × 915 px", build_gallery(root).read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
