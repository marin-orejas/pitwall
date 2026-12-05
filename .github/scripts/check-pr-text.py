import os
import re
import sys

SUBJECT_RE = re.compile(r"^(feat|fix|refactor|test|build|ci|docs|chore)\((backend|android|deploy|github|readme|repo)\): [a-z]")
BRANCH_RE = re.compile(r"^PIT-\d+-[a-z0-9]+(?:-[a-z0-9]+)*$")
TITLE_MAX = 66


def title_problems(title):
    problems = []
    if not SUBJECT_RE.match(title):
        problems.append('the title must be "<type>(<scope>): <lowercase verb> ...", '
                        'e.g. "feat(backend): add the User entity and migration"')
    if len(title) > TITLE_MAX:
        problems.append(f"the title has {len(title)} characters, at most {TITLE_MAX}")
    if title.endswith("."):
        problems.append("the title must not end with a period")
    if ";" in title:
        problems.append("the title must not contain a semicolon")
    if not title.isascii():
        problems.append("the title must be plain ASCII English")
    return problems


def branch_problems(branch):
    if BRANCH_RE.match(branch):
        return []
    return [f'the branch "{branch}" must be "PIT-<n>-<slug>"']


def body_problems(body):
    if body.strip():
        return ["the pull request body must be empty: a pull request has a title only"]
    return []


def main():
    problems = title_problems(os.environ.get("PR_TITLE", ""))
    problems += branch_problems(os.environ.get("HEAD_REF", ""))
    problems += body_problems(os.environ.get("PR_BODY", ""))
    for problem in problems:
        print(f"::error::{problem}")
    if problems:
        return 1
    print("The pull request title, branch and body follow the rules.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
