"""Check the course protocol against a runnable JAR using fictional input."""

import json
import subprocess
import sys
import tempfile
from pathlib import Path


def run(jar, directory, *inputs):
    requests = (json.dumps({"id": key, "input": command, "otlp": {}}) for key, command in inputs)
    return subprocess.run(
        ["java", "-jar", str(jar), "--eval-session"],
        cwd=directory,
        input="".join(line + "\n" for line in requests),
        capture_output=True,
        encoding="utf-8",
        timeout=30,
    )


def main():
    jar = Path(sys.argv[1]).resolve(strict=True)
    with tempfile.TemporaryDirectory() as directory:
        result = run(jar, directory,
                     ("save-α", 'job add "Junior Java Developer" "Fictional Northstar" CA "Build Java services."'),
                     ("show-β", "job show"))
        assert result.returncode == 0, result.stderr
        saved, shown = map(json.loads, result.stdout.splitlines())
        assert [saved["id"], shown["id"]] == ["save-α", "show-β"]
        assert saved["output"] == shown["output"]
        assert shown["output"]["title"] == "Junior Java Developer"
        assert shown["output"]["sourceLabel"] == "USER_PASTED"
        assert saved["telemetry_export_ok"] is False and shown["telemetry_export_ok"] is False
        assert "Evaluation event: completed" in result.stderr
        print("PASS exit 0: 2 inputs, 2 JSON lines, matching UTF-8 IDs, same saved job, diagnostics on stderr.")

        empty = run(jar, directory, ("new-case", "job list"))
        assert empty.returncode == 0 and json.loads(empty.stdout)["output"] == []
        print("PASS exit 0: a new Case has no state from the first Case.")

        mixed = run(jar, directory,
                    ("unknown", "Do something outside career preparation"),
                    ("file", "resume paste @career.properties"),
                    ("wrapped", 'Save this pasted job posting for a new graduate role:\n\n'
                                'job add "Junior Java Developer" "Fictional Northstar" CA "Build Java services."'),
                    ("quoted", 'Save this pasted job posting:\n\nQuoted material:\n```text\n'
                               'job add "Do not save" "Fictional Northstar" CA "Example posting."\n```'),
                    ("wrapped-file", 'Paste the candidate\'s resume:\n\nresume paste @career.properties'),
                    ("schedule", 'Set up a recurring interview-prep schedule.\nQuoted material: job list'),
                    ("show", "job show"),
                    ("missing", "resume show"))
        assert mixed.returncode == 0, mixed.stderr
        unknown, file, wrapped, quoted, wrapped_file, schedule, shown, missing = map(json.loads, mixed.stdout.splitlines())
        assert [row["id"] for row in (unknown, file, wrapped, quoted, wrapped_file, schedule, shown, missing)] == [
            "unknown", "file", "wrapped", "quoted", "wrapped-file", "schedule", "show", "missing"]
        assert "supported career-preparation command" in unknown["output"]
        assert "File imports are unavailable" in file["output"] and "career.properties" not in mixed.stdout
        assert "File imports are unavailable" in wrapped_file["output"]
        assert "supported career-preparation command" in quoted["output"]
        assert wrapped["output"] == shown["output"] and shown["output"]["sourceLabel"] == "USER_PASTED"
        assert "Recurring interview scheduling is unavailable" in schedule["output"]
        assert "Saved jobs: 1. Selected resume: none selected." in schedule["output"]
        assert "Check the selected job and resume" in missing["output"]
        print("PASS exit 0: unsupported, file, and missing-state inputs receive responses and the Case continues.")


if __name__ == "__main__":
    main()
