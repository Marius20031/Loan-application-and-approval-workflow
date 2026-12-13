"""Code size of the two variants (metric 3 in COMPARISON.md): files and lines.

Usage: python3 size.py [backend/src/main/java]

Counts the .java files that implement the loan flow, split by variant:
  naive     = com/loanworkflow/naive
  patterns  = the packages the patterns engine uses for the flow:
              approval, loan, repayment, scoring
Left out of the comparison, and listed on their own line:
  document  = the document rules by loan type. patterns has them in 10 files (strategies, a registry,
              a service); naive has them as one block inside NaiveLoanEngine. Both are counted on their
              own lines, so the flow of each variant is compared without them.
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


NAIVE_DOC_START = "     * The documents a loan type needs"
NAIVE_DOC_END = "    private Loan find("


def naive_split(src):
    """(flow lines, document-rule lines) of NaiveLoanEngine, both without comments and blanks."""
    a = src.index(NAIVE_DOC_START)
    a = src.rindex("    /**", 0, a)
    b = src.index(NAIVE_DOC_END)
    return split_lines(src[:a] + src[b:]), split_lines(src[a:b])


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
    groups = {"patterns": [], "naive": [], "shared": [], "document rules": [], "excluded": []}
    for f in sorted(root.rglob("*.java")):
        text = f.read_text(encoding="utf-8")
        if f.name == "NaiveLoanEngine.java" and NAIVE_DOC_START in text:
            (flow_total, flow_code), (doc_total, doc_code) = naive_split(text)
            groups["naive"].append((f.name, flow_total, flow_code))
            groups["document rules"].append(("(inside NaiveLoanEngine)", doc_total, doc_code))
            continue
        total, code = split_lines(text)
        key = classify(f, root)
        groups["document rules" if key == "document (patterns only)" else key].append((f.name, total, code))

    print("| Group | Files | Lines | Lines of code | Largest file (lines of code) |")
    print("|---|---|---|---|---|")
    for name in ("patterns", "naive", "shared", "document rules", "excluded"):
        items = groups[name]
        if not items:
            continue
        big = max(items, key=lambda i: i[2])
        print("| %s | %d | %d | %d | %s (%d) |" % (
            name, len(items), sum(i[1] for i in items), sum(i[2] for i in items), big[0], big[2]))
    print()
    print("shared: used by both variants (", ", ".join(sorted(SHARED)), ").")
    print("document rules: patterns (10 files) and naive (one block inside its engine) together; not counted for either side.")
    print("excluded: persistence and auth, not part of the comparison.")


if __name__ == "__main__":
    main()
