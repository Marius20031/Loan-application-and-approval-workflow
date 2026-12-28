# API contract

What the backend and the frontend agreed to send each other. The frontend builds its pages against this file and the backend implements it, so neither side has to wait for the other.

## Status

| # | Item | Backend | Frontend | Start after |
|---|------|---------|----------|-------------|
| 1 | [More fields on a loan](#1-more-fields-on-a-loan) | Done | Done | |
| 2 | [List of loans](#2-list-of-loans) | Done | Done | item 1 |
| 3 | [Status history](#3-status-history) | Done | Done | |
| 4 | [Sessions and roles](#4-sessions-and-roles) | Done, except the `Secure` cookie in `prod` | Done | items 1 and 2 |
| 5 | [Loan types and document upload](#5-loan-types-and-document-upload-draft) | Draft, do not build yet | Draft | the team agrees on it |
| 6 | [Repayments](#6-repayments) | To do | Done | |

## How to work with this file

1. Take the first item that is "To do" on your side and whose "Start after" is met. One item per pull request.
2. Build exactly what is written here: the same paths, field names and status codes.
3. In the backend, add new loan operations to `LoanController` and `LoanService`, and test them over HTTP.
4. Set your side of the item to "Done" in the same pull request.
5. If something here does not fit, change this file in a pull request and tell the other side. Do not build something different from what is written.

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
| `POST /login` | `username`, `password` | `message`, `username`, `role`, and the session cookie |
| `GET /me` | | `username`, `role` |
| `POST /logout` | | 204 |
| `POST /loans` | `amount` | 201 and the loan |
| `GET /loans` | `status`, `applicant`, both optional | list of loans |
| `GET /loans/{id}` | | the loan |
| `GET /loans/{id}/history` | | list of `from`, `to`, `at` |
| `POST /loans/{id}/documents` | | the loan |
| `POST /loans/{id}/score` | `monthlyIncome`, `monthlyDebt`, `yearsEmployed`, `missedPayments` | `id`, `status`, `score`, `risk` |
| `POST /loans/{id}/approve` | | the loan |
| `POST /loans/{id}/reject` | `reason` (400 without it, 409 once the loan is approved) | the loan |
| `POST /loans/{id}/disburse` | | the loan |
| `POST /loans/{id}/hold` (from #46) | | the loan |
| `GET /loans/{id}/schedule` | `method`, `rate`, `months` | list of `number`, `payment`, `principal`, `interest`, `remainingBalance` |

"The loan" has the fields of item 1.

To decide: what happens to a loan on hold, and which operation releases it? The frontend will not show a hold button until this is agreed.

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
  "requiredApprovals": 2,
  "rejectionReason": null,
  "rejectedBy": null
}
```

- `score` and `risk` are `null` until the loan is scored. A rejected loan keeps its score.
- `approvedBy` has the usernames in the order they approved, and is `[]` when nobody did.
- `requiredApprovals` is 1 up to and including 10,000, and 2 above.
- `rejectionReason` is the text an approver wrote. `rejectedBy` is their username. Both are `null` when the score rejected the loan.
- `POST /loans/{id}/score` keeps its own answer.

**Done when** tests cover a new loan, a scored loan, and a loan above 10,000 with one approval.

## 2. List of loans

**Why:** the admin home page needs the pending applications, and customers need to find their own loans again.

`GET /loans?status=SUBMITTED&applicant=alice`

- Both parameters are optional and can be combined. Without them, all loans are returned.
- The answer is a list of loans in the format of item 1, newest first by `createdAt`. It is `[]` when nothing matches.
- An unknown `status` returns 400.

`LoanRepository` has no method that lists loans yet. `JpaLoanRepositoryAdapter` implements the same interface, so it needs the new method too.

**Done when** tests cover no filter, each filter, both together, the order, an empty list and an unknown status.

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
- A high risk score gives two entries: `DOCUMENTS_CHECKED` to `SCORED`, then `SCORED` to `REJECTED`.

**Done when** tests cover a new loan, a loan after two steps, a rejected loan, and an unknown id (404).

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
| `POST /loans/{id}/documents`, `/score` | no | yes | no |
| `POST /loans/{id}/disburse`, `/hold` | no | yes | yes |
| `POST /loans/{id}/approve`, `/reject` | no | no | yes |

- The person who prepares a loan never approves it: officers cannot approve, and approvers cannot check documents or score.
- The applicant and the approver come from the session. The `applicant` and `approver` fields in the body are ignored.
- Save who rejected a loan together with the reason. The name comes from the session, not from the body.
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
- Who sets the expiry date of a document?

## 6. Repayments

**Why:** a loan that is paid out stays `REPAYING` forever. Nobody can record a payment, and no loan can reach `CLOSED`. The rate and the number of months are only typed into the schedule page and never saved.

**Paying out sets the terms**

`POST /loans/{id}/disburse` takes the terms and saves them with the loan:

```json
{ "method": "annuity", "rate": 10, "months": 12 }
```

- `method` is `annuity` or `fixed-principal`. `rate` is the yearly interest in percent, from 0 to 100. `months` is a whole number from 1 to 360. A missing or wrong value returns 400, and the loan is not paid out.
- The terms never change after the payout.
- Every endpoint that returns the loan gets two more fields: `terms`, in the format above, and `overduePayments`, the number of payments that are late. `GET /loans` needs both too: the "Overdue" list for staff asks for `status=REPAYING` and shows the loans where `overduePayments` is above 0.
- `terms` is `null` and `overduePayments` is 0 before the payout, and for loans that were paid out before this item.

**The payments of a loan**

`GET /loans/{id}/payments` returns one entry for each month, in order:

```json
[
  { "number": 1, "dueDate": "2027-01-28", "payment": 1054.99, "principal": 954.99, "interest": 100.00, "remainingBalance": 11045.01, "status": "PAID", "paidAt": "2027-01-27T10:15:00Z" },
  { "number": 2, "dueDate": "2027-02-28", "payment": 1054.99, "principal": 962.95, "interest": 92.04, "remainingBalance": 10082.06, "status": "OVERDUE", "paidAt": null },
  { "number": 3, "dueDate": "2027-03-28", "payment": 1054.99, "principal": 970.97, "interest": 84.02, "remainingBalance": 9111.09, "status": "OPEN", "paidAt": null }
]
```

- The amounts are the same as in `/schedule` for these terms.
- `dueDate` is a date without a time. Payment 1 is due one month after the payout date, payment 2 two months after it, and so on. Always count from the payout date: a loan paid out on 31 January has payments due on 28 February and 31 March.
- A payment that is not paid is `OVERDUE` from the day after its due date, and `OPEN` until then. Days are counted in UTC. Compare with the `Clock` when somebody asks, so no job has to run and tests can choose the date.
- The list is `[]` when `terms` is `null`.

**Paying**

`POST /loans/{id}/payments` with `{ "number": 2 }` pays that month in full and returns the loan. No real money moves.

- Payments are made in order. When `number` is not the first unpaid payment, the answer is 409. This way a double click cannot pay two months. The database also allows each payment number only once for a loan.
- A customer can pay before the due date.
- After the last payment the loan becomes `CLOSED`, which also adds an entry to its history.
- 400 without a `number`, 409 when the loan is not `REPAYING`.

**Who can do what**

| Endpoint | APPLICANT | OFFICER | APPROVER |
|----------|-----------|---------|----------|
| `GET /loans/{id}/payments` | own loans only | yes | yes |
| `POST /loans/{id}/payments` | own loans only | no | no |

`SecurityConfig` refuses every endpoint it does not know, so it needs a rule for both.

**Not in this version:** late fees, partial payments, paying everything back early, and reminders.

**For the demo:** `DatabaseSeeder` adds a loan that was paid out three and a half months ago, with payments 1 and 2 paid and payment 3 late. It also gives terms to the sample loan that is already `REPAYING`. Sample loans are only added to an empty database.

**The frontend is ready.** It shows the payments as soon as a loan has `terms`. Until then it works as before: today's backend ignores the body of `/disburse`, so the terms are lost and the schedule page stays a calculator. Loans paid out in that time have no terms.

**Where it goes in the backend**

- `SecurityConfig`: a rule for each new endpoint, see the table above.
- `LoanController`: use `findFor` for both, so another person's loan is a 404. `months` and `number` have to be refused when they are missing or not whole numbers. Jackson turns 1.5 into 1 unless it is told not to.
- `LoanService`: the terms and the paid payments, with `restore...` methods like the one for `rejectedBy`. Take the amounts from the existing `RepaymentStrategy` classes. The payout date is the time of the history entry with `to` = `DISBURSED`, so it does not have to be saved again.
- `LoanResponse`: `terms` and `overduePayments`.
- `LoanApplicationEntity`: columns for the method, the rate and the months. They have to allow `null`, because there are loans in the database already.
- A new table for the paid payments: loan, number, time, and a unique constraint on loan and number, like `ApprovalRecordEntity`. Only save what was paid, and calculate the rest.
- `JpaLoanRepositoryAdapter`: save both and read them back. It also keeps loans in memory (`activeLoans`). When saving a payment fails, remove the loan from there, or the app shows a payment that is not in the database.
- Use the `Clock` that is injected, not `Clock.systemUTC()`, so tests can move the date.
- Tests that pay out a loan need the terms in the body now.
- Set item 6 to "Done", add both endpoints to "What exists today", and describe repayments in the README.

**Done when** tests cover each wrong term (400), a due date at the end of a month, a payment on its due date and one day later, paying in order, paying the same number twice (409), the last payment closing the loan, `overduePayments` in the list, the terms and payments after a restart (`clearCache`), 403 for staff who try to pay, 404 for another person's loan, and a loan paid out without terms.
