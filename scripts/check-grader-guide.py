"""Check that every Grader's Guide row points to an existing repository heading."""

import re
from pathlib import Path
from urllib.parse import unquote


def anchors(document):
    seen = {}
    for line in document.read_text(encoding="utf-8").splitlines():
        match = re.match(r"^#{1,6}\s+(.+?)\s*#*$", line)
        if match:
            slug = re.sub(r"[^\w\s-]", "", match[1].lower()).replace(" ", "-")
            count = seen.get(slug, 0)
            seen[slug] = count + 1
            yield f"{slug}-{count}" if count else slug


def main():
    root = Path(__file__).resolve().parent.parent
    readme = root / "README.md"
    guide = readme.read_text(encoding="utf-8").partition("## Grader's Guide\n")[2].split("\n## ", 1)[0]
    rows = [line for line in guide.splitlines() if line.startswith("| §")]
    if not rows:
        raise SystemExit("No Grader's Guide rows found")
    errors = []
    for row in rows:
        _, section, requirement, status, evidence, _ = (column.strip() for column in row.split("|"))
        label = f"{section} {requirement}"
        link = re.fullmatch(r"\[[^\]]+\]\(([^\s#]+)#([^\s)]+)\)", evidence)
        if status not in {"✅", "❌"} or link is None:
            errors.append(f"{label}: expected a status and one relative file#heading link")
            continue
        relative = Path(unquote(link[1]))
        path = root / relative
        if relative.is_absolute():
            errors.append(f"{label}: expected a relative link")
        elif not path.resolve().is_relative_to(root) or not path.is_file():
            errors.append(f"{label}: missing or non-repository file {link[1]}")
        elif unquote(link[2]) not in set(anchors(path)):
            errors.append(f"{label}: missing heading {link[2]} in {link[1]}")
    if errors:
        raise SystemExit("\n".join(errors))
    print(f"PASS: {len(rows)} Grader's Guide links resolve to repository headings.")


if __name__ == "__main__":
    main()
