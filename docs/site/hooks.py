"""What GitHub shows and MkDocs does not know, so that the same files are good for both."""

import re
from pathlib import Path

from mkdocs.structure.files import File

ROOT = Path(__file__).resolve().parents[2]
EXTRA = {
    "style.css": ROOT / "docs/site/style.css",
    "images/icon.png": ROOT / "fastlane/metadata/android/en-US/images/icon.png",
}
NOTE = re.compile(r"^> \[!(\w+)\]\n((?:^>.*\n?)+)", re.MULTILINE)
OUTSIDE = re.compile(r"\]\(((?:\.\./)+)([^)#\s]+)")


def on_files(files, config):
    images = {f"images/{image.name}": image for image in (ROOT / "docs/images").glob("*.png")}
    for uri, path in (EXTRA | images).items():
        files.append(File.generated(config, uri, abs_src_path=str(path)))
    return files


def on_page_markdown(markdown, page, config, files):
    # Only the first page has pictures of a fixed width.
    text = markdown.replace('src="../images/', 'src="images/')
    return OUTSIDE.sub(lambda link: _outside(link, config), NOTE.sub(_note, text))


def _note(note):
    lines = [line.removeprefix(">").strip() for line in note[2].splitlines()]
    return f"!!! {note[1].lower()}\n" + "\n".join(f"    {line}" for line in lines) + "\n"


def _outside(link, config):
    """The pictures come with the website, and the other files are in the repository."""
    path = link[2]
    if path.startswith("images/"):
        return f"]({path}"
    folder = "docs/" if link[1] == "../" else ""
    if not (ROOT / folder / path).exists():
        raise ValueError(f"{link[1]}{path} does not exist")
    return f"]({config['extra']['repository']}/blob/main/{folder}{path}"
