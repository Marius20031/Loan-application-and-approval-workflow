# API contract

What the backend and the frontend agreed to send each other. The frontend builds its pages against this file and the backend implements it, so neither side has to wait for the other.

## Status

| # | Item | Backend | Frontend | Start after |
|---|------|---------|----------|-------------|
| 1 | [More fields on a loan](#1-more-fields-on-a-loan) | To do | To do | #46 is merged |
| 2 | [List of loans](#2-list-of-loans) | To do | To do | item 1, #38 is merged |
| 3 | [Status history](#3-status-history) | To do | To do | #46 is merged |
| 4 | [Sessions and roles](#4-sessions-and-roles) | To do | To do | items 1 and 2 |
| 5 | [Loan types and document upload](#5-loan-types-and-document-upload-draft) | Draft, do not build yet | Draft | the team agrees on it |

## How to work with this file

1. Take the first item that is "To do" on your side and whose "Start after" is met. One item per pull request.
2. Build exactly what is written here: the same paths, field names and status codes.
3. In the backend, `loan.variant` picks one of two engines. Add new loan operations to `LoanEngine` and to **both** `PatternsLoanEngine` and `NaiveLoanEngine`. Test them over HTTP and include the test class in `EngineContractTest`, so it runs on both.
4. Set your side of the item to "Done" in the same pull request.
5. If something here does not fit, change this file in a pull request and tell the other side. Do not build something different from what is written.

Changing the engines also changes the results in `COMPARISON.md` (lines of code, complexity, memory). Run the measurements again before presenting them.

## Rules for every endpoint

- JSON in and out. Field names are camelCase, enum values are written as in the Java enums (`DOCUMENTS_CHECKED`).
- Amounts are JSON numbers. Times are ISO 8601 in UTC: `"2026-12-25T17:30:00Z"`.
- A field without a value is `null`. It is not left out.
- Errors are `{"error": "text the user can read"}`. The frontend shows this text as it is.

| Code | When |
|------|------|
| 400 | The input is missing or not valid |
| 401 | Not signed in |
| 403 | Signed in, but the role does not allow it (from item 4) |
| 404 | No loan with this id |
| 409 | The loan is not in a status that allows this step, or an approval rule refuses it |

## What exists today

| Endpoint | Body or parameters | Answer |
|----------|--------------------|--------|
| `POST /login` | `username`, `password` | `message`, `username`, `role` |
| `POST /loans` | `applicant`, `amount` | 201 and the loan |
| `GET /loans/{id}` | | the loan |
| `POST /loans/{id}/documents` | | the loan |
| `POST /loans/{id}/score` | `monthlyIncome`, `monthlyDebt`, `yearsEmployed`, `missedPayments` | `id`, `status`, `score`, `risk` |
| `POST /loans/{id}/approve` | `approver` | the loan |
| `POST /loans/{id}/disburse` | | the loan |
| `POST /loans/{id}/hold` (from #46) | | the loan |
| `GET /loans/{id}/schedule` | `method`, `rate`, `months` | list of `number`, `payment`, `principal`, `interest`, `remainingBalance` |

"The loan" is `id`, `status` and `amount` today. Item 1 adds to it.

To decide: what happens to a loan on hold? In `PatternsLoanEngine` it can be scored again, which releases it. `NaiveLoanEngine` refuses that, so the loan stays on hold forever. The frontend will not show a hold button until both do the same.

## 1. More fields on a loan

**Why:** an approver who opens a loan cannot see its credit score, or whether somebody already approved it.

Every endpoint that returns the loan returns this:

```json
{
  "id": "5a20ae5d-8525-435b-a25f-710d64915dbd",
  "applicant": "alice",
  "amount": 25000,
  "status": "SCORED",
  "createdAt": "2026-12-25T17:30:00Z",
  "score": 690,
  "risk": "MEDIUM",
  "approvedBy": ["carol"],
  "requiredApprovals": 2
}
```

- `score` and `risk` are `null` until the loan is scored. A rejected loan keeps its score.
- `approvedBy` has the usernames in the order they approved, and is `[]` when nobody did.
- `requiredApprovals` is 1 up to and including 10,000, and 2 above.
- `POST /loans/{id}/score` keeps its own answer.

Watch out in `NaiveLoanEngine`: `score` is an `int`, so it is 0 instead of `null` before scoring, and `approvers` is a `HashSet`, which does not keep the order.

**Done when** tests on both engines cover a new loan, a scored loan, and a loan above 10,000 with one approval.

## 2. List of loans

**Why:** the admin home page needs the pending applications, and customers need to find their own loans again.

`GET /loans?status=SUBMITTED&applicant=alice`

- Both parameters are optional and can be combined. Without them, all loans are returned.
- The answer is a list of loans in the format of item 1, newest first by `createdAt`. It is `[]` when nothing matches.
- An unknown `status` returns 400.

`LoanRepository` has no method that lists loans yet. The JPA adapter from #38 implements the same interface, so it needs the new method too.

**Done when** tests on both engines cover no filter, each filter, both together, the order, an empty list and an unknown status.

## 3. Status history

**Why:** the loan page will show when each step happened. Both engines already record this, only the endpoint is missing.

`GET /loans/{id}/history`

```json
[
  { "from": "SUBMITTED", "to": "DOCUMENTS_CHECKED", "at": "2026-12-25T17:31:10Z" },
  { "from": "DOCUMENTS_CHECKED", "to": "SCORED", "at": "2026-12-25T17:32:45Z" }
]
```

- Oldest first. Submitting the loan is not a change, so a new loan returns `[]`.
- A first approval that is not enough does not change the status, so it is not in the list.
- A high risk score gives two entries: `DOCUMENTS_CHECKED` to `SCORED`, then `SCORED` to `REJECTED`. `PatternsLoanEngine` does this already. `NaiveLoanEngine` records one, straight to `REJECTED`, so it has to change together with `NaiveHistoryTest`, which expects one.

**Done when** tests on both engines cover a new loan, a loan after two steps, a rejected loan, and an unknown id (404).

## 4. Sessions and roles

**Why:** today only the frontend separates customers from staff. Anyone who calls the API directly can approve a loan with any name. Reloading the page also signs the user out.

**Sign-in**

- `POST /login` also starts a session. The session cookie is `HttpOnly` and `SameSite=Strict`, and `Secure` in the `prod` profile. Create a new session id at sign-in.
- `GET /me` returns `{"username": "carol", "role": "APPROVER"}`, or 401 when nobody is signed in.
- `POST /logout` ends the session and returns 204.

**Who can do what**

| Endpoint | APPLICANT | OFFICER | APPROVER |
|----------|-----------|---------|----------|
| `POST /loans` | yes | no | no |
| `GET /loans`, `GET /loans/{id}`, `/history`, `/schedule` | own loans only | yes | yes |
| `POST /loans/{id}/documents`, `/score`, `/disburse`, `/hold` | no | yes | yes |
| `POST /loans/{id}/approve` | no | no | yes |

- The applicant and the approver come from the session. The `applicant` and `approver` fields in the body are ignored.
- For an applicant, `GET /loans` only returns their own loans, whatever the parameters are. Another person's loan returns 404, so the answer does not reveal that it exists.

**Done when** tests cover 401 without a session, 403 for each "no" in the table, 404 for another person's loan, and an `approver` in the body that is ignored.

## 5. Loan types and document upload (draft)

Not agreed yet. This is a starting point for the discussion.

- `POST /loans` also takes `loanType`: `PERSONAL`, `AUTO`, `MORTGAGE` or `BUSINESS`.
- `GET /loans/{id}/files` returns the required document types and the uploaded files with their status.
- `POST /loans/{id}/files` uploads one file with its document type. PDF, PNG or JPG, up to 5 MB.
- `GET /loans/{id}/files/{fileId}` downloads it.
- `POST /loans/{id}/files/{fileId}/accept` and `/reject` (with a `reason`) are for staff.
- `POST /loans/{id}/documents` returns 409 and names what is missing until every required document is accepted.

To decide:

- Where are the files stored? `DocumentEntity` only has the file name and hash.
- Does the naive engine get this too?
- Who sets the expiry date of a document?
