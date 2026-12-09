"""Publishes the Gradle build/GameTest log tail into the GitHub CheckRun output via the REST API.

This keeps full compiler errors and GameTest results readable through api.github.com even in
environments that cannot reach GitHub's external log-archive CDN.
"""
from __future__ import annotations

import json
import os
import pathlib
import sys
import urllib.request

MAX_TEXT_CHARS = 60_000


def gh_api(token: str, method: str, url: str, payload: dict | None = None) -> dict:
    data = json.dumps(payload).encode("utf-8") if payload is not None else None
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Authorization", f"Bearer {token}")
    req.add_header("Accept", "application/vnd.github+json")
    req.add_header("X-GitHub-Api-Version", "2022-11-28")
    if data is not None:
        req.add_header("Content-Type", "application/json")
    with urllib.request.urlopen(req, timeout=30) as resp:
        body = resp.read().decode("utf-8")
        return json.loads(body) if body else {}


def main() -> int:
    token = os.environ["GH_TOKEN"]
    repo = os.environ["GITHUB_REPOSITORY"]
    run_id = os.environ["GITHUB_RUN_ID"]
    runner_name = os.environ.get("RUNNER_NAME", "")
    base = f"https://api.github.com/repos/{repo}"

    jobs = gh_api(token, "GET", f"{base}/actions/runs/{run_id}/jobs?per_page=100").get("jobs", [])
    job = next((j for j in jobs if j.get("runner_name") == runner_name and runner_name), None)
    if job is None and jobs:
        job = jobs[0]
    if job is None:
        print("No job found for check-run log upload", file=sys.stderr)
        return 0

    log_files = os.environ.get("LOG_FILES", "build-output.log,gametest-output.log")
    sections: list[str] = []
    for log_name in [n.strip() for n in log_files.split(",") if n.strip()]:
        path = pathlib.Path(log_name)
        if path.exists():
            text = path.read_text(encoding="utf-8", errors="replace")
            sections.append(f"===== {log_name} =====\n{text}")

    libs = sorted(pathlib.Path("build/libs").glob("*.jar"))
    if libs:
        jar_lines = "\n".join(f"- {p.name} ({p.stat().st_size:,} bytes)" for p in libs)
        sections.append(f"===== Built artifacts =====\n{jar_lines}")

    combined = "\n\n".join(sections) if sections else "No Gradle log captured."
    if len(combined) > MAX_TEXT_CHARS:
        combined = "... [truncated head] ...\n" + combined[-MAX_TEXT_CHARS:]

    step_lines = []
    if job.get("steps"):
        for s in job["steps"]:
            mark = {"success": "PASS", "failure": "FAIL", "skipped": "SKIP"}.get(
                s.get("conclusion") or "", (s.get("status") or "").upper()
            )
            step_lines.append(f"{mark}: {s['name']}")
    summary = "\n".join(step_lines)

    gh_api(
        token,
        "PATCH",
        f"{base}/check-runs/{job['id']}",
        {
            "output": {
                "title": "SKYLLA Gradle Build & GameTest Report",
                "summary": summary or "Build report attached.",
                "text": combined,
            }
        },
    )
    print(f"Published {len(combined)} log chars to check run {job['id']}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
