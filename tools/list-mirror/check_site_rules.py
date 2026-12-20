#!/usr/bin/env python3
"""Checks web/rules/site-rules.json before it is deployed to phones.

Usage: check_site_rules.py FILE
Exit 0 when the file is fine; exit 1 and one problem per line otherwise.

It checks only what the Android tests cannot see from a workflow: the file is JSON of schema 1,
and its listRules keep Instagram and LinkedIn hide-only (no uBlock Origin scriptlets and no
network rules for them, because those sites can notice a modified client).
"""

import json
import re
import sys

SUPPORTED_SCHEMA = 1
HIDE_ONLY_DOMAINS = ("instagram.com", "linkedin.com")
# domains, then a cosmetic marker (## #@# #?# #@?#), then the body, as in build.py.
COSMETIC = re.compile(r"^([^#\s]*)(#@?\??#)(.+)$", re.ASCII)
SCRIPTLET_PREFIX = "+js("


def covers(domain, host):
    return host == domain or host.endswith("." + domain)


def names_hide_only_site(text):
    lowered = text.lower()
    return any(domain in lowered for domain in HIDE_ONLY_DOMAINS)


def rule_problems(line):
    """Problems with one listRules line; empty when it is fine."""
    match = COSMETIC.match(line.strip())
    if not match:
        # Not cosmetic, so a network rule (||host^, @@..., /regex/ and so on).
        if names_hide_only_site(line):
            return [f"network rule for a hide-only site: {line[:80]}"]
        return []
    domains = [d.strip().lower().lstrip("~") for d in match.group(1).split(",") if d.strip()]
    # A rule for www.linkedin.com or for linkedin.com both reach the site.
    hide_only = any(covers(d, site) or covers(site, d) for d in domains for site in HIDE_ONLY_DOMAINS)
    if hide_only and match.group(3).startswith(SCRIPTLET_PREFIX):
        return [f"scriptlet for a hide-only site: {line[:80]}"]
    return []


def check(text):
    """All problems in the file's text; empty when it may be deployed."""
    try:
        root = json.loads(text)
    except ValueError as error:
        return [f"not valid JSON: {error}"]
    if not isinstance(root, dict):
        return ["top level must be an object"]
    problems = []
    if root.get("schema") != SUPPORTED_SCHEMA:
        problems.append(f"schema must be {SUPPORTED_SCHEMA}")
    rules = root.get("listRules", [])
    if not isinstance(rules, list) or not all(isinstance(r, str) for r in rules):
        return problems + ["listRules must be a list of text"]
    for line in rules:
        problems.extend(rule_problems(line))
    return problems


def main():
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    try:
        with open(sys.argv[1], encoding="utf-8") as handle:
            problems = check(handle.read())
    except OSError as error:
        problems = [f"cannot read file: {error}"]
    for problem in problems:
        print(problem)
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
