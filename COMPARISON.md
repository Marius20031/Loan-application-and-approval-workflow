# Comparison

We implement the same loan flow twice and compare the two implementations on maintainability, correctness and performance.

## The two implementations

Both sit behind the `LoanEngine` interface and answer the same endpoints. `loan.variant=patterns` (default) or `loan.variant=naive` picks one.

| | patterns | naive |
|---|---|---|
| Structure | many small classes | one class (`NaiveLoanEngine`) |
| Repayment and scoring | Strategy | conditions inside the methods |
| Loan status | State (`LoanStatus`) | text values |
| Notifications | Observer (`StatusListener`) | counters in the same class |
| Entry point | Facade (`LoanService`) | the engine itself |
| Wiring and storage | Dependency Injection, Repository | shared static store |

## What we compare and how

| # | Metric | How | Status |
|---|--------|-----|--------|
| 1 | Cyclomatic complexity | `python3 backend/measure/complexity.py <path>` | done |
| 2 | Change effort | the same three changes in both (a repayment method, a scoring rule, a status), then count files and lines with `git diff --stat`. See `backend/measure/results-change-effort.md` | done |
| 3 | Code size | `python3 backend/measure/size.py`: files and lines of code per variant | done |
| 4 | Correctness | the same HTTP tests on both (`EngineContractTest`), `cd backend && mvn test` | done |
| 5 | Concurrency | 10,000 loans through the full flow on 16 threads, then check statuses and the notification counter | done |
| 6 | Response time | run the engine directly, with warm-up and repeated runs, report mean and median | done |
| 7 | Memory | heap before and after 10,000 loans | done |
| 8 | Scalability | the same run with 10,000 and 100,000 loans | done |
| 9 | Imports (coupling) | `python3 backend/measure/imports.py backend/src/main/java --engines` | see note |

Metric 9 has its script on the `docs/comparison` branch. It is not part of this change.

Run everything and draw the charts with `python3 backend/measure/run_all.py` (`--quick` for a short run). The results and charts are in `backend/measure/out/`.

Performance is measured on the engine directly, without Spring and HTTP, so the framework does not hide differences. HTTP time is reported separately.

## Results so far

Cyclomatic complexity (`backend/measure/results-complexity.md`):

| Variant | Methods | Total | Worst method | Average |
|---|---|---|---|---|
| patterns | 45 | 92 | 8 | 2.0 |
| naive | 10 | 51 | 15 | 5.1 |

Per method, naive is higher. The total is higher for patterns, because the same logic is split over more methods and files. Both go in the report.

### Engine measurements

From one full run on one laptop (`backend/measure/out/results.md` has the tables and the machine). JVM timings move a little between runs, so repeat the run before quoting a number.

| Metric | patterns | naive |
|---|---|---|
| Lines of code (the flow; the document rules of both variants are counted separately) | 514 | 261 |
| Concurrency: 10,000 loans, wrong status or errors | 0 | 0 |
| Concurrency: notifications counted out of 50000 | 50000 | 33838 |
| Response time per loan, median | 1.7 us | 1.7 us |
| Memory per loan | 0.43 KB | 0.26 KB |

Both variants now do the same things: the same flow, the same status history, one notification per status change, and the same document rules by loan type. The document rules are covered by tests that run each case through both variants and compare the answers. They are not exposed over HTTP in either variant, so they do not enter the HTTP tests or the timings.

Under concurrency the patterns variant counts every notification (its counter is atomic). The naive variant loses roughly a quarter to a third of them (25% to 32% over several runs), because its counter is a plain `int`. The statuses of the loans are correct in both.

### Change effort

The same three changes in both variants (details in `backend/measure/results-change-effort.md`):

| Variant | Files touched | Lines added | Lines removed | Hardest method, before and after |
|---|---|---|---|---|
| patterns | 5 | 48 | 3 | 8 to 9 |
| naive | 1 | 26 | 2 | 15 to 18 |

For these three changes naive needed fewer lines and files, but its hardest method got harder. Three changes, all additions, made once: read it as an indication.

## Rules

- Same inputs, same rules and the same tests for both.
- We do not assume either variant wins on every metric.
- We report what we measure, including when there is no difference.
