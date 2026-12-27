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
