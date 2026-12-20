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

    # The Pages job sets this: a bad committed file must not stop the mirror deploy (the gate
    # holds it back instead). Android CI runs the same check through check_site_rules.py.
    @unittest.skipIf(os.environ.get("SKIP_PUBLISHED_FILE_TEST") == "1", "checked by Android CI instead")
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
            import urllib.error

            gate_site_rules.restore_live(path, None, urllib.error.HTTPError("u", 404, "nf", {}, None))
            self.assertFalse(os.path.exists(path))

    def test_restore_live_deletes_only_after_a_404(self):
        import tempfile
        import urllib.error

        def make(folder):
            path = os.path.join(folder, "site-rules.json")
            with open(path, "w") as handle:
                handle.write("new")
            return path

        not_found = urllib.error.HTTPError("u", 404, "nf", {}, None)
        timeout = urllib.error.HTTPError("u", 503, "down", {}, None)
        with tempfile.TemporaryDirectory() as folder:
            path = make(folder)
            self.assertTrue(gate_site_rules.restore_live(path, None, timeout))
            self.assertTrue(os.path.exists(path))
            self.assertTrue(gate_site_rules.restore_live(path, None, OSError("offline")))
            self.assertTrue(os.path.exists(path))
            self.assertFalse(gate_site_rules.restore_live(path, None, not_found))
            self.assertFalse(os.path.exists(path))

    def test_main_signals_changed_and_hold_through_github_output(self):
        import tempfile
        import urllib.error
        from unittest import mock

        with tempfile.TemporaryDirectory() as folder:
            rules_path = os.path.join(folder, "site-rules.json")
            out_path = os.path.join(folder, "out")
            with open(rules_path, "w") as handle:
                handle.write(self.GOOD)
            argv = ["g", rules_path, "--live-url", "http://x", "--repo", "o/r"]
            # The summary goes to a scratch file too, so this test never writes fake sections
            # into a real Pages run's job summary.
            env = {"GITHUB_OUTPUT": out_path, "GITHUB_STEP_SUMMARY": os.path.join(os.path.dirname(out_path), "summary.md")}

            def run(fetch, reason):
                open(out_path, "w").close()
                with mock.patch.object(sys, "argv", argv), mock.patch.dict(os.environ, env), \
                        mock.patch.object(gate_site_rules, "http_get", fetch), \
                        mock.patch.object(gate_site_rules, "commits_holding_file", lambda p: ["a"]), \
                        mock.patch.object(gate_site_rules, "verdict", lambda *a: reason):
                    gate_site_rules.main()
                with open(out_path) as handle:
                    return handle.read()

            def old(url, token=None):
                return "old"

            def down(url, token=None):
                raise urllib.error.URLError("offline")

            self.assertEqual("site_rules_changed=true\n", run(old, None))
            self.assertEqual("", run(old, "CI pending"))
            self.assertEqual("hold_deploy=true\n", run(down, "CI pending"))
            # Unreadable live copy: nothing is known to have changed, so no "changed" signal that
            # would switch off the scheduled run's fail-closed path.
            self.assertEqual("", run(down, None))

            def missing(url, token=None):
                raise urllib.error.HTTPError(url, 404, "Not Found", None, None)

            self.assertEqual("site_rules_changed=true\n", run(missing, None))

    def test_blob_lookup_of_a_missing_file_is_none_not_a_crash(self):
        import subprocess
        import tempfile

        with tempfile.TemporaryDirectory() as folder:
            def git(*args):
                subprocess.run(["git", "-c", "user.name=t", "-c", "user.email=t@t", *args],
                               cwd=folder, check=True, capture_output=True, text=True)

            git("init", "-q")
            with open(os.path.join(folder, "a.txt"), "w") as handle:
                handle.write("a")
            git("add", "a.txt")
            git("commit", "-q", "-m", "one")
            old = os.getcwd()
            os.chdir(folder)
            try:
                self.assertIsNone(gate_site_rules.blob_at("HEAD", "web/rules/site-rules.json"))
                self.assertIsNotNone(gate_site_rules.blob_at("HEAD", "a.txt"))
            finally:
                os.chdir(old)


class CommitsHoldingFileTest(unittest.TestCase):
    def test_side_branch_commits_from_before_the_change_are_left_out(self):
        import subprocess
        import tempfile

        with tempfile.TemporaryDirectory() as folder:
            def git(*args):
                return subprocess.run(
                    ["git", "-c", "user.name=t", "-c", "user.email=t@t", *args],
                    cwd=folder, check=True, capture_output=True, text=True,
                ).stdout.strip()

            def commit(message, content=None):
                if content is not None:
                    os.makedirs(os.path.join(folder, "web"), exist_ok=True)
                    with open(os.path.join(folder, "web", "f.json"), "w") as handle:
                        handle.write(content)
                else:
                    open(os.path.join(folder, message), "w").close()
                git("add", "-A")
                git("commit", "-m", message)
                return git("rev-parse", "HEAD")

            git("init", "-q", "-b", "main")
            commit("base", "old")
            git("checkout", "-q", "-b", "side")
            side = commit("side-work")
            git("checkout", "-q", "main")
            changed = commit("change", "new")
            git("merge", "-q", "--no-ff", "-m", "merge", "side")
            head = git("rev-parse", "HEAD")

            cwd = os.getcwd()
            os.chdir(folder)
            try:
                found = gate_site_rules.commits_holding_file("web/f.json")
            finally:
                os.chdir(cwd)
            self.assertEqual(changed, found[0])
            self.assertIn(head, found)
            self.assertNotIn(side, found)


if __name__ == "__main__":
    unittest.main()
