"""Run with: python3 -I -m unittest discover -s tools/list-mirror"""

import json
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import build  # noqa: E402
import check_site_rules  # noqa: E402
import gate_site_rules  # noqa: E402

HEALTHY = {"x.com": 30, "linkedin.com": 20, "reddit.com": 10, "instagram.com": 5, "mastodon.social": 0}


def rules(host, count, marker="##"):
    return [f"{host}{marker}.ad-{i}" for i in range(count)]


class SiteCountTest(unittest.TestCase):
    def test_lines_are_counted_per_site(self):
        counts = build.site_counts(
            rules("x.com", 2) + rules("twitter.com", 1) + rules("www.reddit.com", 3) + ["a.com##.x"]
        )
        self.assertEqual(3, counts["x.com"])
        self.assertEqual(3, counts["reddit.com"])
        self.assertEqual(0, counts["instagram.com"])

    def test_excluded_domain_does_not_count(self):
        self.assertEqual(0, build.site_counts(["~x.com##.ad"])["x.com"])

    def test_a_line_naming_two_sites_counts_for_both(self):
        counts = build.site_counts(["x.com,reddit.com##.ad"])
        self.assertEqual((1, 1), (counts["x.com"], counts["reddit.com"]))


class FloorTest(unittest.TestCase):
    def test_healthy_counts_pass(self):
        self.assertEqual([], build.floor_problems(HEALTHY))

    def test_a_site_at_its_floor_passes_and_one_below_fails(self):
        at_floor = dict(HEALTHY, **{"instagram.com": build.SITE_FLOORS["instagram.com"]})
        self.assertEqual([], build.floor_problems(at_floor))
        below = dict(HEALTHY, **{"instagram.com": build.SITE_FLOORS["instagram.com"] - 1})
        self.assertEqual(1, len(build.floor_problems(below)))

    def test_mastodon_is_not_enforced(self):
        self.assertEqual([], build.floor_problems(dict(HEALTHY, **{"mastodon.social": 0})))

    def test_a_missing_site_fails(self):
        self.assertEqual(4, len(build.floor_problems({})))

    def test_summary_shows_the_diff(self):
        new = rules("x.com", 3)
        live = rules("x.com", 2) + ["x.com##.gone"]
        text = build.summary_table(build.site_counts(new), live, new)
        self.assertIn("+1 / -1", text)


class SiteRulesCheckTest(unittest.TestCase):
    def file(self, rules_list=None, schema=1):
        return json.dumps({"schema": schema, "version": "v1", "tweaks": {}, "listRules": rules_list or []})

    def test_a_plain_file_passes(self):
        self.assertEqual([], check_site_rules.check(self.file(["x.com#@#.ad", "linkedin.com#@#.feed"])))

    def test_published_file_passes(self):
        path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "web", "rules", "site-rules.json")
        with open(path, encoding="utf-8") as handle:
            self.assertEqual([], check_site_rules.check(handle.read()))

    def test_bad_json_and_schema_fail(self):
        self.assertTrue(check_site_rules.check("{nope"))
        self.assertTrue(check_site_rules.check("[]"))
        self.assertTrue(check_site_rules.check(self.file(schema=2)))

    def test_scriptlets_on_hide_only_sites_fail_but_not_elsewhere(self):
        for host in ("instagram.com", "www.linkedin.com"):
            self.assertTrue(check_site_rules.check(self.file([f"{host}##+js(set, a, b)"])), host)
        self.assertEqual([], check_site_rules.check(self.file(["x.com##+js(set, a, b)", "reddit.com##+js(set, a, b)"])))

    def test_network_rules_on_hide_only_sites_fail(self):
        for line in ("||instagram.com/api^", "@@||linkedin.com^$script", "||cdn.example^$domain=linkedin.com"):
            self.assertTrue(check_site_rules.check(self.file([line])), line)
        self.assertEqual([], check_site_rules.check(self.file(["||ads.example^$domain=x.com"])))


class GateTest(unittest.TestCase):
    GOOD = json.dumps({"schema": 1, "version": "v1", "listRules": []})

    def test_any_successful_run_among_the_commits_passes(self):
        runs = {"a": [{"conclusion": "cancelled"}], "b": [{"conclusion": "success"}]}
        self.assertTrue(gate_site_rules.ci_passed(["a", "b"], lambda sha: runs.get(sha, [])))

    def test_no_successful_run_fails(self):
        runs = {"a": [{"conclusion": "failure"}]}
        self.assertFalse(gate_site_rules.ci_passed(["a", "b"], lambda sha: runs.get(sha, [])))

    def test_verdict_allows_a_checked_file_with_green_ci(self):
        self.assertIsNone(gate_site_rules.verdict(self.GOOD, ["a"], lambda sha: [{"conclusion": "success"}]))

    def test_verdict_holds_back_pending_ci_a_bad_file_and_a_broken_lookup(self):
        self.assertIn("CI", gate_site_rules.verdict(self.GOOD, ["a"], lambda sha: []))
        self.assertIn("check failed", gate_site_rules.verdict("{", ["a"], lambda sha: [{"conclusion": "success"}]))
        self.assertIn("could not read", gate_site_rules.verdict(self.GOOD, ["a"], self.boom))
        self.assertIn("no commit", gate_site_rules.verdict(self.GOOD, [], lambda sha: []))

    @staticmethod
    def boom(sha):
        raise OSError("offline")

    def test_restore_live_writes_the_live_copy_or_removes_the_file(self):
        import tempfile

        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "site-rules.json")
            with open(path, "w") as handle:
                handle.write("new")
            gate_site_rules.restore_live(path, "old")
            with open(path) as handle:
                self.assertEqual("old", handle.read())
            gate_site_rules.restore_live(path, None)
            self.assertFalse(os.path.exists(path))


if __name__ == "__main__":
    unittest.main()
