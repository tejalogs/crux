#!/usr/bin/env python3
"""Keeps an untested site-rules.json from reaching phones.

Usage: gate_site_rules.py FILE --live-url URL --repo OWNER/NAME
Run it in the Pages job before the deploy. When FILE differs from the live copy, it must pass
check_site_rules.py and the Android CI run (the unit tests, including the compatibility test
against released parsers) must have succeeded for the commit that last changed it, or for a
later commit (CI cancels older runs when a newer push arrives, and a later commit holds the same
file). Otherwise FILE is replaced by the live copy and a warning goes to the job summary.
It always exits 0: the mirror deploy goes on either way, except when the live copy could not be
fetched for a reason other than "not there" (HTTP 404) and the new file is held back: then it
writes hold_deploy=true to $GITHUB_OUTPUT so the workflow leaves the live site untouched.
When it lets a changed file through it writes site_rules_changed=true, so the workflow rebuilds
and deploys instead of skipping on "mirror unchanged".
"""

import json
import os
import subprocess
import sys
import urllib.error
import urllib.request

# python3 -I does not put the script's folder on the path, so add it for the sibling module.
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import check_site_rules  # noqa: E402

CI_WORKFLOW = "android.yml"
MAX_COMMITS = 20
TIMEOUT = 30
USER_AGENT = "Crux-site-rules-gate"
HTTP_NOT_FOUND = 404
OUTPUT_CHANGED = "site_rules_changed"
OUTPUT_HOLD = "hold_deploy"
SITE_RULES_BLOB_SUFFIX = ":web/rules/site-rules.json"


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
    """The commit that last changed the file, then the later commits on its line of history up to HEAD.

    --ancestry-path leaves out side-branch commits that forked before the change and were merged
    afterwards: they hold an older file, so a green CI run on them proves nothing. The blob check
    is a second guard: only commits whose copy of the file equals HEAD's count.
    """
    changed = git("log", "-1", "--format=%H", "--", path)
    if not changed:
        return []
    later = git("rev-list", "--ancestry-path", f"{changed[0]}..HEAD")
    head_blob = blob_at("HEAD", path)
    holding = [sha for sha in changed + later if head_blob and blob_at(sha, path) == head_blob]
    return holding[:MAX_COMMITS]


def blob_at(sha, path):
    """The file's blob id at [sha], or None when that commit has no such file (a side branch may
    have moved or deleted it before restoring it), so one odd commit can't crash the gate."""
    result = subprocess.run(["git", "rev-parse", f"{sha}:{path}"], capture_output=True, text=True)
    return result.stdout.strip() if result.returncode == 0 else None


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


def set_output(name, value):
    """Passes a value to later workflow steps (a no-op outside GitHub Actions)."""
    path = os.environ.get("GITHUB_OUTPUT")
    if path:
        with open(path, "a", encoding="utf-8") as handle:
            handle.write(f"{name}={value}\n")


def is_not_found(error):
    """True when the live site answered 404: the file is not there, as opposed to unreachable."""
    return isinstance(error, urllib.error.HTTPError) and error.code == HTTP_NOT_FOUND


def restore_live(path, live, fetch_error=None):
    """Put the live copy back. Returns True when the deploy must be skipped to protect the live site.

    The file is deleted only when the live site answered 404 (nothing live to fall back to; better
    no file than an unchecked one). After any other fetch failure the live file probably exists,
    so deploying without it would remove it: hold the whole deploy instead.
    """
    if live is not None:
        with open(path, "w", encoding="utf-8") as handle:
            handle.write(live)
        return False
    if is_not_found(fetch_error):
        if os.path.exists(path):
            os.remove(path)
        return False
    return True


def main():
    args = sys.argv[1:]
    if len(args) != 5 or args[1] != "--live-url" or args[3] != "--repo":
        print(__doc__)
        return 2
    path, live_url, repo = args[0], args[2], args[4]
    fetch_error = None
    try:
        live = http_get(live_url)
    except Exception as error:
        live = None
        fetch_error = error
        print(f"live site rules not read ({error})", file=sys.stderr)
    with open(path, encoding="utf-8") as handle:
        text = handle.read()
    if live == text:
        print("site rules unchanged", file=sys.stderr)
        return 0
    reason = verdict(text, commits_holding_file(path), make_runs_for(repo, os.environ.get("GITHUB_TOKEN")))
    if reason is None:
        note("### Site rules\n\nChanged and verified: deploying the new file.")
        # Only a real, known change turns off the workflow's "nothing changed" shortcut. When the
        # live copy couldn't be read at all, nothing is known to have changed, and the scheduled
        # run must keep failing closed instead of deploying without its mirror.
        if live is not None or is_not_found(fetch_error):
            set_output(OUTPUT_CHANGED, "true")
        return 0
    hold = restore_live(path, live, fetch_error)
    if hold:
        set_output(OUTPUT_HOLD, "true")
        note(f"### Site rules\n\n**Warning:** the new site-rules.json was held back ({reason}) and the live copy could not be read, so this deploy is skipped to leave the live site as it is.")
        return 0
    note(f"### Site rules\n\n**Warning:** the new site-rules.json was held back ({reason}). The live copy stays; a later run deploys it once it passes.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
