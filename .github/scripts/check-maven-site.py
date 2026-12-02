"""Verify the Maven module site at its GitHub Pages project URL."""

import sys
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import unquote, urljoin, urlsplit


SITE_URL = "https://lorenzobettini.github.io/p2composite-maven-plugin/"


class Page(HTMLParser):
    def __init__(self, path):
        super().__init__()
        self.anchors = set()
        self.references = []
        self.feed(path.read_text(encoding="utf-8"))
        self.close()

    def handle_starttag(self, tag, attrs):
        for attr, value in attrs:
            if not value:
                continue
            if attr == "id" or (tag == "a" and attr == "name"):
                self.anchors.add(value)
            if attr in ("href", "src"):
                self.references.append((self.getpos()[0], value))


def main(site):
    markdown = Path("p2composite-maven-plugin/src/site/markdown")
    required = {
        "index.html",
        "plugin-info.html",
        "run-mojo.html",
        "add-repository-mojo.html",
        "remove-repository-mojo.html",
        "copy-repository-mojo.html",
        "deploy-mojo.html",
    }
    required.update(
        str(page.relative_to(markdown).with_suffix(".html"))
        for page in markdown.rglob("*.md")
    )
    missing = [page for page in sorted(required) if not (site / page).is_file()]
    if missing:
        sys.exit(f"Missing generated pages in {site}: {', '.join(missing)}")

    base = urlsplit(SITE_URL)
    pages = {
        path.relative_to(site).as_posix(): Page(path)
        for path in sorted(site.rglob("*.html"))
    }
    errors = []
    checked = 0
    for path, page in pages.items():
        for line, reference in page.references:
            target = urlsplit(urljoin(urljoin(SITE_URL, path), reference))
            if target.hostname != base.hostname:
                continue
            checked += 1
            location = f"{path}:{line}: {reference}"
            if not target.path.startswith(base.path):
                errors.append(f"{location} points outside {base.path}")
                continue
            relative = unquote(target.path.removeprefix(base.path))
            if not relative or relative.endswith("/"):
                relative += "index.html"
            if not (site / relative).is_file():
                errors.append(f"{location} points to a missing file")
            elif (target.fragment and relative in pages
                  and unquote(target.fragment) not in pages[relative].anchors):
                errors.append(f"{location} points to a missing anchor")

    if errors:
        sys.exit("\n".join(errors))
    print(f"Checked {len(pages)} HTML pages and {checked} local references under {SITE_URL}")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
