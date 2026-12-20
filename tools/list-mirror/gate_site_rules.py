#!/usr/bin/env python3
"""Keeps an untested site-rules.json from reaching phones.

Usage: gate_site_rules.py FILE --live-url URL --repo OWNER/NAME
Run it in the Pages job before the deploy. When FILE differs from the live copy, it must pass
check_site_rules.py and the Android CI run (the unit tests, including the compatibility test
against released parsers) must have succeeded for the commit that last changed it, or for a
later commit (CI cancels older runs when a newer push arrives, and a later commit holds the same
file). Otherwise FILE is replaced by the live copy and a warning goes to the job summary.
It always exits 0: the mirror deploy goes on either way.
"""

import json
import os
import subprocess
import sys
import urllib.request

# python3 -I does not put the script's folder on the path, so add it for the sibling module.
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import check_site_rules  # noqa: E402

CI_WORKFLOW = "android.yml"
MAX_COMMITS = 20
TIMEOUT = 30
USER_AGENT = "Crux-site-rules-gate"


def http_get(url, token=None):
    headers = {"User-Agent": USER_AGENT}
    if token:
        headers["Authorization"] = f"Bearer {token}"
        headers["Accept"] = "application/vnd.github+json"
    request = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(request, timeout=TIMEOUT) as response:
        return response.read().decode("utf-8")


def git(*args):
    return subprocess.run(["git", *args], check=True, capture_output=True, text=True).stdout.split()


def commits_holding_file(path):
    """The commit that last changed the file, then every later commit up to HEAD (all hold the same file)."""
    changed = git("log", "-1", "--format=%H", "--", path)
    if not changed:
        return []
    later = git("rev-list", f"{changed[0]}..HEAD")
    return (changed + later)[:MAX_COMMITS]


def ci_passed(commits, runs_for):
    """True when any commit has a completed, successful CI run. runs_for(sha) returns run dicts."""
    return any(run.get("conclusion") == "success" for sha in commits for run in runs_for(sha))


def make_runs_for(repo, token):
    def runs_for(sha):
        url = f"https://api.github.com/repos/{repo}/actions/workflows/{CI_WORKFLOW}/runs?head_sha={sha}&status=completed"
        return json.loads(http_get(url, token)).get("workflow_runs", [])

    return runs_for


def verdict(text, commits, runs_for):
    """Why the file may not be deployed, or None when it may."""
    problems = check_site_rules.check(text)
    if problems:
        return "check failed: " + "; ".join(problems)
    if not commits:
        return "no commit found for the file"
    try:
        if not ci_passed(commits, runs_for):
            return "Android CI has not succeeded for its commit yet"
    except Exception as error:  # cannot tell, so do not ship it
        return f"could not read Android CI results ({error})"
    return None


def note(text):
    print(text, file=sys.stderr)
    path = os.environ.get("GITHUB_STEP_SUMMARY")
    if path:
        with open(path, "a", encoding="utf-8") as handle:
            handle.write(text + "\n")


def restore_live(path, live):
    if live is not None:
        with open(path, "w", encoding="utf-8") as handle:
            handle.write(live)
    elif os.path.exists(path):
        os.remove(path)  # nothing live to fall back to; better no file than an unchecked one


def main():
    args = sys.argv[1:]
    if len(args) != 5 or args[1] != "--live-url" or args[3] != "--repo":
        print(__doc__)
        return 2
    path, live_url, repo = args[0], args[2], args[4]
    try:
        live = http_get(live_url)
    except Exception as error:
        live = None
        print(f"live site rules not read ({error})", file=sys.stderr)
    with open(path, encoding="utf-8") as handle:
        text = handle.read()
    if live == text:
        print("site rules unchanged", file=sys.stderr)
        return 0
    reason = verdict(text, commits_holding_file(path), make_runs_for(repo, os.environ.get("GITHUB_TOKEN")))
    if reason is None:
        note("### Site rules\n\nChanged and verified: deploying the new file.")
        return 0
    restore_live(path, live)
    note(f"### Site rules\n\n**Warning:** the new site-rules.json was held back ({reason}). The live copy stays; a later run deploys it once it passes.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
