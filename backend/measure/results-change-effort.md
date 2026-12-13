# Metric 2: change effort

The same three changes made to both variants. Both pass the same tests (`EngineContractTest`, 150 tests).

| Change | What it does |
|---|---|
| Repayment method | new method `bullet`: interest only, the principal with the last installment |
| Scoring rule | debt above income lowers the score by 50 |
| Status | new status `ON_HOLD` for a scored loan, with a `hold` endpoint |

## Lines and files touched (production code, tests not counted)

| Variant | Files touched | Lines added | Lines removed |
|---|---|---|---|
| patterns | 5 | 48 | 3 |
| naive | 1 | 26 | 2 |

Both variants also share the HTTP layer, which changed once: `LoanController` (+7, -1) and `LoanEngine` (+2). Not counted above.

Files per variant:

- patterns: `BulletStrategy` (new, 26 lines), `PatternsLoanEngine` (+10), `LoanStatus` (+4, -2), `LoanService` (+5), `RuleBasedScoringStrategy` (+3)
- naive: `NaiveLoanEngine` (+26, -2)

## How to read it

For these three changes the naive variant needed fewer lines and fewer files. The result goes against the idea that patterns make a change cheaper, so it is reported as it is.

Why it can look this way, and what the number does not say:

- The patterns variant spreads one rule over several files, so a change touches more places, but each place is small and the existing code stays as it was. In naive, one big class takes all three changes, so it grows and its methods get longer.
- Lines added do not measure how hard the change is to get right. The naive engine's `schedule` method now has three branches in one method, and `score` grew too.
- Only three changes were tried, all of them additions. A change that touches an existing rule everywhere (for example a new field on every loan) could come out differently.
- The numbers are from one person making each change once.

## What the changes did to complexity

Measured on the flow packages with `complexity.py`, before and after the three changes (same rules as `results-complexity.md`):

| Variant | When | Methods | Total | Worst method | Average |
|---|---|---|---|---|---|
| patterns | before | 64 | 111 | 8 (`allowedNext`) | 1.7 |
| patterns | after | 68 | 121 | 9 (`allowedNext`) | 1.8 |
| naive | before | 12 | 53 | 15 (`score`) | 4.4 |
| naive | after | 13 | 61 | 18 (`schedule`) | 4.7 |

The naive variant needed fewer lines, but its hardest method got harder (15 to 18) and the average per method went up more. In patterns the worst method moved from 8 to 9 and the average from 1.7 to 1.8, because each change landed in its own small class. This is the usual argument for patterns, and here it shows in complexity and not in lines.
