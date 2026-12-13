#!/usr/bin/env python3
"""Runs every measurement of COMPARISON.md and draws the charts.

    python3 backend/measure/run_all.py            # full run, takes a few minutes
    python3 backend/measure/run_all.py --quick    # small numbers, about 30 seconds

What it does, in order:
  1. python3 complexity.py   -> metric 1  (cyclomatic complexity)
  2. python3 imports.py      -> metric 9  (imports), only if the file exists
  3. python3 size.py         -> metric 3  (code size)
  4. mvn test                -> metric 4  (the same HTTP tests on both variants)
  5. EngineMeasure           -> metrics 5 to 8 (concurrency, time, memory, scalability)
Then it writes, into backend/measure/out/ :
  results.md                 the numbers as tables
  results.json               the same numbers, for other tools
  chart-*.png                one chart per measurement (light), plus -dark versions

Metric 2 (change effort) is done by hand: add a repayment method, a scoring rule and a
status to both variants, then count with `git diff --stat`.
The numbers are for this machine. Run it twice and compare: JVM timings move a little.
"""
import json
import platform
import re
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
BACKEND = HERE.parent
OUT = HERE / "out"

# Slots 1 and 2 of the reference palette. Both modes pass the validator (CVD 24.7 / 26.8).
COLORS = {
    "light": {"patterns": "#2a78d6", "naive": "#eb6834", "surface": "#fcfcfb",
              "text": "#0b0b0b", "muted": "#52514e", "grid": "#e3e2de"},
    "dark": {"patterns": "#3987e5", "naive": "#d95926", "surface": "#1a1a19",
             "text": "#ffffff", "muted": "#c3c2b7", "grid": "#34332f"},
}


def run(cmd, cwd=BACKEND, check=True):
    print("$", " ".join(cmd), flush=True)
    done = subprocess.run(cmd, cwd=cwd, capture_output=True, text=True)
    if check and done.returncode != 0:
        print(done.stdout[-3000:], done.stderr[-3000:], sep="\n")
        sys.exit("FAILED: " + " ".join(cmd))
    return done.stdout


# ---- 1. read the markdown tables the tools print -------------------------

def tables(text):
    """Every markdown table in the text, as a list of dicts."""
    found, rows = [], []
    for line in text.splitlines() + [""]:
        if line.startswith("|"):
            rows.append([c.strip() for c in line.strip().strip("|").split("|")])
        else:
            if len(rows) >= 3:
                head = rows[0]
                found.append([dict(zip(head, r)) for r in rows[2:]])
            rows = []
    return found


def number(s):
    m = re.search(r"-?\d+(?:\.\d+)?", s.replace(",", ""))
    return float(m.group(0)) if m else float("nan")


def section(report, title):
    m = re.search(r"## %s\n(.*?)(?=\n## |\Z)" % re.escape(title), report, re.S)
    return m.group(1) if m else ""


# ---- 2. run everything ----------------------------------------------------

def collect(quick):
    data = {"machine": {"os": platform.platform(), "python": platform.python_version()}}

    java = BACKEND / "src" / "main" / "java"
    data["complexity_text"] = run([sys.executable, str(HERE / "complexity.py"), str(java)], check=False)
    if (HERE / "imports.py").exists():
        data["imports_text"] = run([sys.executable, str(HERE / "imports.py"), str(java), "--engines"], check=False)
    data["size_text"] = run([sys.executable, str(HERE / "size.py"), str(java)])
    data["size"] = tables(data["size_text"])[0]

    print("running the HTTP tests on both variants (metric 4)...", flush=True)
    test = run(["mvn", "-q", "-o", "-Dtest=EngineContractTest*", "test"], check=False)
    data["correctness"] = {"passed": "BUILD FAILURE" not in test and "FAIL" not in test}
    surefire = list((BACKEND / "target" / "surefire-reports").glob("TEST-*EngineContractTest*.xml"))
    total = sum(int(m.group(1)) for f in surefire
                for m in [re.search(r'tests="(\d+)"', f.read_text(errors="replace")[:3000])] if m)
    data["correctness"]["tests"] = total

    flags = ["-Dmeasure=true", "-Dtest=EngineMeasure"]
    if quick:
        flags += ["-Dmeasure.runs=3", "-Dmeasure.loans=2000", "-Dmeasure.large=10000"]
    print("measuring concurrency, time, memory, scalability...", flush=True)
    report = run(["mvn", "-q", "-o", *flags, "test"])
    start = report.find("# Engine measurements")
    data["engine_report"] = report[start:] if start >= 0 else report

    r = data["engine_report"]
    data["concurrency"] = tables(section(r, "5. Concurrency"))[0]
    data["time"] = tables(section(r, "6. Response time"))[0]
    data["memory"] = tables(section(r, "7. Memory"))[0]
    data["scalability"] = tables(section(r, "8. Scalability"))[0]
    return data


# ---- 3. charts -------------------------------------------------------------

def charts(data):
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt

    def style(mode):
        c = COLORS[mode]
        plt.rcParams.update({
            "figure.facecolor": c["surface"], "axes.facecolor": c["surface"], "savefig.facecolor": c["surface"],
            "text.color": c["text"], "axes.labelcolor": c["muted"], "axes.edgecolor": c["grid"],
            "xtick.color": c["muted"], "ytick.color": c["muted"], "axes.titlecolor": c["text"],
            "axes.spines.top": False, "axes.spines.right": False, "font.size": 11, "axes.titlesize": 13,
            "axes.titleweight": "bold", "axes.titlelocation": "left",
        })
        return c

    def by(rows, key="Variant"):
        return {r[key]: r for r in rows}

    def bars(ax, c, values, unit, fmt="%.1f"):
        """Two bars, one per variant, with the value written above each (direct labels)."""
        names = ["patterns", "naive"]
        xs = range(len(names))
        top = max(values) if max(values) > 0 else 1
        ax.bar(xs, values, width=0.5, color=[c[n] for n in names], edgecolor=c["surface"], linewidth=2)
        for x, v in zip(xs, values):
            ax.text(x, v + top * 0.02, (fmt % v) + " " + unit, ha="center", va="bottom", color=c["text"])
        ax.set_xticks(list(xs))
        ax.set_xticklabels(names)
        ax.set_ylim(0, top * 1.18)
        ax.grid(axis="y", color=c["grid"], linewidth=0.8)
        ax.set_axisbelow(True)
        ax.tick_params(length=0)

    made = []
    for mode in ("light", "dark"):
        c = style(mode)
        suffix = "" if mode == "light" else "-dark"

        def save(fig, name):
            path = OUT / ("chart-%s%s.png" % (name, suffix))
            fig.savefig(path, dpi=160, bbox_inches="tight")
            plt.close(fig)
            made.append(path.name)

        # metric 3: code size
        size = by(data["size"], "Group")
        fig, ax = plt.subplots(figsize=(6, 4))
        bars(ax, c, [number(size["patterns"]["Lines of code"]), number(size["naive"]["Lines of code"])], "lines", "%d")
        ax.set_title("Code size: lines of code")
        ax.set_ylabel("lines of code (no blanks, no comments)")
        save(fig, "size")

        # metric 5: concurrency (time) + errors
        conc = by(data["concurrency"])
        fig, ax = plt.subplots(figsize=(6, 4))
        bars(ax, c, [number(conc["patterns"]["Time (ms)"]), number(conc["naive"]["Time (ms)"])], "ms", "%d")
        ax.set_title("Concurrency: time for %s loans in parallel" % conc["patterns"]["Loans done"])
        ax.set_ylabel("milliseconds (lower is faster)")
        save(fig, "concurrency-time")

        # metric 5: counters under concurrency (naive only keeps counters)
        n = conc["naive"]
        if n["Expected"] != "n/a":
            counted, expected = number(n["Notifications counted"]), number(n["Expected"])
            fig, ax = plt.subplots(figsize=(6, 4))
            xs = [0, 1]
            ax.bar(xs, [expected, counted], width=0.5, color=[c["muted"], c["naive"]], edgecolor=c["surface"], linewidth=2)
            for x, v in zip(xs, [expected, counted]):
                ax.text(x, v + expected * 0.02, "%d" % v, ha="center", va="bottom", color=c["text"])
            ax.set_xticks(xs)
            ax.set_xticklabels(["expected", "counted by naive"])
            ax.set_ylim(0, expected * 1.18)
            ax.set_title("Concurrency: notification counter")
            ax.set_ylabel("notifications")
            ax.grid(axis="y", color=c["grid"], linewidth=0.8)
            ax.set_axisbelow(True)
            ax.tick_params(length=0)
            lost = expected - counted
            ax.set_title("Concurrency: notification counter\n%d of %d lost (%.0f%%)" % (lost, expected, 100 * lost / expected),
                         linespacing=1.5)
            save(fig, "concurrency-counter")

        # metric 6: response time
        t = by(data["time"])
        fig, ax = plt.subplots(figsize=(6, 4))
        bars(ax, c, [number(t["patterns"]["Median"]), number(t["naive"]["Median"])], "us", "%.1f")
        ax.set_title("Response time: median per loan")
        ax.set_ylabel("microseconds per loan, full flow")
        top = 0
        for x, name in enumerate(["patterns", "naive"]):
            lo, hi = number(t[name]["Fastest run"]), number(t[name]["Slowest run"])
            top = max(top, hi)
            ax.plot([x + 0.32, x + 0.32], [lo, hi], color=c["muted"], linewidth=2, solid_capstyle="round", zorder=5)
            ax.text(x + 0.38, (lo + hi) / 2, "runs %.1f to %.1f" % (lo, hi), color=c["muted"], va="center", fontsize=9)
        ax.set_ylim(0, top * 1.15)
        ax.set_xlim(-0.5, 2.0)
        save(fig, "time")

        # metric 7: memory
        m = by(data["memory"])
        fig, ax = plt.subplots(figsize=(6, 4))
        bars(ax, c, [number(m["patterns"]["KB per loan"]), number(m["naive"]["KB per loan"])], "KB", "%.2f")
        ax.set_title("Memory: heap per loan")
        ax.set_ylabel("KB per loan (create only)")
        save(fig, "memory")

        # metric 8: scalability, time per loan at two sizes
        rows = data["scalability"]
        sizes = sorted({int(number(r["Loans"])) for r in rows})
        fig, ax = plt.subplots(figsize=(6, 4))
        for name in ("patterns", "naive"):
            pts = sorted((int(number(r["Loans"])), number(r["Per loan (us)"])) for r in rows if r["Variant"] == name)
            ax.plot([p[0] for p in pts], [p[1] for p in pts], color=c[name], linewidth=2, marker="o", markersize=8,
                    markeredgecolor=c["surface"], markeredgewidth=2)
            ax.text(pts[-1][0], pts[-1][1], "  " + name, color=c["text"], va="center")
        ax.set_xscale("log")
        ax.set_xticks(sizes)
        ax.set_xticklabels(["{:,}".format(s) for s in sizes])
        ax.set_ylim(bottom=0)
        ax.set_xlim(sizes[0] * 0.7, sizes[-1] * 3)
        ax.set_title("Scalability: time per loan")
        ax.set_xlabel("loans")
        ax.set_ylabel("microseconds per loan")
        ax.grid(axis="y", color=c["grid"], linewidth=0.8)
        ax.set_axisbelow(True)
        ax.tick_params(length=0)
        save(fig, "scalability")
    return sorted(set(made))


# ---- 4. write the results --------------------------------------------------

def write_results(data, chart_names, quick):
    machine = [l for l in data["engine_report"].splitlines() if l.startswith(("Machine:", "Settings:"))]
    lines = ["# Results", "",
             "Taken on this machine. Run `python3 backend/measure/run_all.py` to repeat it.",
             "Mode: " + ("quick (small numbers)" if quick else "full"), ""]
    lines += [l + "  " for l in machine] + [""]
    lines += ["## 1. Cyclomatic complexity", "", "```", data["complexity_text"].strip(), "```", ""]
    if data.get("imports_text"):
        lines += ["## 9. Imports (coupling)", "", "```", data["imports_text"].strip(), "```", ""]
    lines += ["## 3. Code size", "", data["size_text"].strip(), ""]
    c = data["correctness"]
    lines += ["## 4. Correctness", "",
              "The same HTTP tests on both variants: %s (%d tests run in `EngineContractTest`)." % (
                  "all passed" if c["passed"] else "SOME FAILED", c["tests"]), ""]
    lines += [data["engine_report"].split("\n", 1)[1].split("\n\n", 2)[-1].strip() if False else
              "\n".join(l for l in data["engine_report"].splitlines() if not l.startswith(("# Engine", "Machine:", "Settings:"))).strip(), ""]
    lines += ["## Charts", ""] + ["![%s](%s)" % (n[:-4], n) for n in chart_names if "-dark" not in n]
    (OUT / "results.md").write_text("\n".join(lines) + "\n", encoding="utf-8")

    keep = {k: v for k, v in data.items() if k.endswith(("_text", "_report")) is False}
    (OUT / "results.json").write_text(json.dumps(keep, indent=2), encoding="utf-8")


def main():
    quick = "--quick" in sys.argv
    OUT.mkdir(exist_ok=True)
    try:
        import matplotlib  # noqa: F401
    except ImportError:
        sys.exit("matplotlib is needed for the charts: pip3 install matplotlib")
    data = collect(quick)
    names = charts(data)
    write_results(data, names, quick)
    print("\nDone. Open", OUT / "results.md")
    print("Charts:", ", ".join(n for n in names if "-dark" not in n))


if __name__ == "__main__":
    main()
