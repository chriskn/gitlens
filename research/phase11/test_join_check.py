"""Tests of join_check.py with small synthetic tables: the fallback over the source file name and the folding of nested classes."""
import csv
import os
import subprocess
import sys
import tempfile
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
JARLENS = ["Class", "Package", "WMC", "Source File"]
GITLENS = ["class_fqn", "package_name", "repo_path", "commit_count_total", "main_author"]


def write(path, header, rows):
    with open(path, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(header)
        w.writerows(rows)


def run(jarlens_rows, gitlens_rows, *extra):
    with tempfile.TemporaryDirectory() as d:
        j, g = os.path.join(d, "j.csv"), os.path.join(d, "g.csv")
        write(j, JARLENS, jarlens_rows)
        write(g, GITLENS, gitlens_rows)
        p = subprocess.run([sys.executable, os.path.join(HERE, "join_check.py"), j, g, "--own-prefix", "a.", *extra], capture_output=True, text=True)
        return p.returncode, p.stdout


class JoinCheckTest(unittest.TestCase):
    def test_nested_classes_fold_into_the_outer_class(self):
        code, out = run(
            [["a.b.Foo", "a.b", "3", "Foo.java"], ["a.b.Foo$Inner", "a.b", "1", "Foo.java"]],
            [["a.b.Foo", "a.b", "src/a/b/Foo.java", "5", "Ann"]],
        )
        self.assertEqual(0, code, out)
        self.assertIn("(nested folded): 1", out)
        self.assertIn("found by class_fqn:                1", out)

    def test_kotlin_file_class_is_found_by_package_and_source_file(self):
        code, out = run(
            [["a.b.UtilsKt", "a.b", "2", "Utils.kt"]],
            [["a.b.Utils", "a.b", "src/a/b/Utils.kt", "2", "Ann"]],
        )
        self.assertEqual(0, code, out)
        self.assertIn("found by package + source file:    1", out)

    def test_several_classes_in_one_file_are_found_by_the_file(self):
        code, out = run(
            [["a.b.Main", "a.b", "1", "Main.kt"], ["a.b.Helper", "a.b", "1", "Main.kt"]],
            [["a.b.Main", "a.b", "src/a/b/Main.kt", "4", "Ann"]],
        )
        self.assertEqual(0, code, out)
        self.assertIn("found by package + source file:    1", out)

    def test_libraries_outside_the_prefix_are_not_counted(self):
        code, out = run(
            [["a.b.Foo", "a.b", "1", "Foo.java"], ["org.lib.X", "org.lib", "1", "X.java"]],
            [["a.b.Foo", "a.b", "Foo.java", "1", "Ann"]],
        )
        self.assertEqual(0, code, out)
        self.assertIn("(nested folded): 1", out)

    def test_below_the_target_the_exit_code_is_one_and_the_class_is_listed(self):
        code, out = run([["a.b.Missing", "a.b", "1", "Missing.java"]], [["a.b.Other", "a.b", "Other.java", "1", "Ann"]])
        self.assertEqual(1, code)
        self.assertIn("a.b.Missing", out)

    def test_generated_packages_are_left_out_of_the_target(self):
        rows = [["a.grammar.Lexer", "a.grammar", "1", "Lexer.java"]] + [["a.b.C%d" % i, "a.b", "1", "C%d.java" % i] for i in range(20)]
        git = [["a.b.C%d" % i, "a.b", "C%d.java" % i, "1", "Ann"] for i in range(20)]
        code, out = run(rows, git)
        self.assertEqual(0, code, out)
        self.assertIn("of which generated: 1", out)

    def test_the_top_list_uses_commits_times_wmc(self):
        code, out = run(
            [["a.b.Big", "a.b", "50", "Big.java"], ["a.b.Small", "a.b", "2", "Small.java"]],
            [["a.b.Big", "a.b", "Big.java", "10", "Ann"], ["a.b.Small", "a.b", "Small.java", "100", "Bob"]],
            "--top", "1",
        )
        self.assertIn("Big", out.split("top 1")[1])


if __name__ == "__main__":
    unittest.main()
