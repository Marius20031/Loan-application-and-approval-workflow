"""Code size of the two variants (metric 3 in COMPARISON.md): files and lines.

Usage: python3 size.py [backend/src/main/java]

Counts the .java files that implement the loan flow, split by variant:
  naive     = com/loanworkflow/naive
  patterns  = the packages the patterns engine uses for the flow:
              approval, loan, repayment, scoring
Left out of the comparison, and listed on their own line:
  document  = the document check by loan type (10 files). The naive engine has no
              equivalent, so counting it for patterns only would make patterns look bigger
              than it is for the same work.
  persistence (JPA entities: both variants keep loans in memory) and auth (the login).
Lines are counted three ways: all lines, lines of code (no blank lines, no comments),
and the blank/comment rest. Comments are removed with the same rules as complexity.py.
"""
import re
import sys
from pathlib import Path

# Packages that make up the patterns variant of the flow.
FLOW_PACKAGES = {"approval", "loan", "repayment", "scoring"}

# Code that belongs to the HTTP layer and serves both variants.
SHARED = {"LoanController.java", "LoanEngine.java", "LoanResponse.java", "ScoreResponse.java",
          "ApiExceptionHandler.java", "LoanWorkflowApplication.java"}


def split_lines(src):
    total = len(src.splitlines())
    no_comments = re.sub(r"/\*.*?\*/", lambda m: "\n" * m.group(0).count("\n"), src, flags=re.S)
    no_comments = re.sub(r"//[^\n]*", "", no_comments)
    code = sum(1 for line in no_comments.splitlines() if line.strip())
    return total, code


def classify(path, root):
    rel = path.relative_to(root)
    if "naive" in rel.parts:
        return "naive"
    if path.name in SHARED:
        return "shared"
    if rel.parts[-2] in FLOW_PACKAGES:
        return "patterns"
    if rel.parts[-2] == "document":
        return "document (patterns only)"
    return "excluded"


def main():
    root = Path(sys.argv[1] if len(sys.argv) > 1 else "backend/src/main/java")
    groups = {"patterns": [], "naive": [], "shared": [], "document (patterns only)": [], "excluded": []}
    for f in sorted(root.rglob("*.java")):
        total, code = split_lines(f.read_text(encoding="utf-8"))
        groups[classify(f, root)].append((f.name, total, code))

    print("| Group | Files | Lines | Lines of code | Largest file (lines of code) |")
    print("|---|---|---|---|---|")
    for name in ("patterns", "naive", "shared", "document (patterns only)", "excluded"):
        items = groups[name]
        if not items:
            continue
        big = max(items, key=lambda i: i[2])
        print("| %s | %d | %d | %d | %s (%d) |" % (
            name, len(items), sum(i[1] for i in items), sum(i[2] for i in items), big[0], big[2]))
    print()
    print("shared: used by both variants (", ", ".join(sorted(SHARED)), ").")
    print("document (patterns only): the naive engine has no document check, so it is not counted for either side.")
    print("excluded: persistence and auth, not part of the comparison.")


if __name__ == "__main__":
    main()
