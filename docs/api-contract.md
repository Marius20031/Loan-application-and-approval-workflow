# API contract

What the backend and the frontend agreed to send each other. The frontend builds its pages against this file and the backend implements it, so neither side has to wait for the other.

## Status

| # | Item | Backend | Frontend | Start after |
|---|------|---------|----------|-------------|
| 1 | [More fields on a loan](#1-more-fields-on-a-loan) | Done | Done | |
| 2 | [List of loans](#2-list-of-loans) | Done | Done | item 1 |
| 3 | [Status history](#3-status-history) | Done | Done | |
| 4 | [Sessions and roles](#4-sessions-and-roles) | Done, except the `Secure` cookie in `prod` | Done | items 1 and 2 |
| 5 | [Loan types and document upload](#5-loan-types-and-document-upload) | Done | Done | item 6, both change the same files |
| 6 | [Repayments](#6-repayments) | Done | Done | |
| 7 | [Register](#7-register) | Done | Done | |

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
| `POST /register` | `username`, `password` | 201, the same body as `POST /login`, and the session cookie |
| `POST /loans` | `amount` | 201 and the loan |
| `GET /loans` | `status`, `applicant`, both optional | list of loans |
| `GET /loans/{id}` | | the loan |
| `GET /loans/{id}/history` | | list of `from`, `to`, `at` |
| `POST /loans/{id}/documents` | | the loan |
| `POST /loans/{id}/score` | `monthlyIncome`, `monthlyDebt`, `yearsEmployed`, `missedPayments` | `id`, `status`, `score`, `risk` |
| `POST /loans/{id}/approve` | | the loan |
| `POST /loans/{id}/reject` | `reason` (400 without it, 409 once the loan is approved) | the loan |
| `POST /loans/{id}/disburse` | `method`, `rate`, `months` | the loan |
| `POST /loans/{id}/hold` (from #46) | | the loan |
| `GET /loans/{id}/files` | | list of `type` and `file` (or `null`) |
| `POST /loans/{id}/files?type=...` | multipart, one part `file` | the same list |
| `GET /loans/{id}/files/{fileId}` | | the file itself |
| `POST /loans/{id}/files/{fileId}/accept` | `expiryDate` | the same list |
| `POST /loans/{id}/files/{fileId}/reject` | `reason` | the same list |
| `GET /loans/{id}/payments` | | list of `number`, `dueDate`, `payment`, `principal`, `interest`, `remainingBalance`, `status`, `paidAt` |
| `POST /loans/{id}/payments` | `number` | the loan |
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

## 5. Loan types and document upload

**Why:** an officer confirms that the documents are complete, but there are no documents to look at. The backend already knows which ones each loan type needs (`DocumentRequirementRegistry`), and nothing uses it.

**The loan type**

- `POST /loans` also takes `loanType`: `PERSONAL`, `AUTO`, `MORTGAGE` or `BUSINESS`. Without it the loan is `PERSONAL`. An unknown value returns 400.
- Every endpoint that returns the loan also returns `loanType`. Loans that exist already are `PERSONAL` in the database, unless they are sample loans.

**The documents of a loan.** Every loan type needs the same two documents: `IDENTITY_CARD` and `PROOF_OF_INCOME`, whatever the amount.

`GET /loans/{id}/files` returns one entry for each document the loan needs, with the file the customer added or `null`:

```json
[
  { "type": "IDENTITY_CARD", "file": { "id": "0b6e...", "name": "id-card.pdf", "status": "VERIFIED", "uploadedAt": "2026-12-28T10:15:00Z", "expiryDate": "2031-05-01", "rejectionReason": null } },
  { "type": "PROOF_OF_INCOME", "file": { "id": "77c1...", "name": "payslip.pdf", "status": "REJECTED", "uploadedAt": "2026-12-28T10:16:00Z", "expiryDate": null, "rejectionReason": "This is from last year." } },
  { "type": "PROPERTY_DEED", "file": null }
]
```

- `type` is a `DocumentType` and `status` a `DocumentStatus`. The order is always the same.
- `expiryDate` is a date without a time. The document is valid through that day, in UTC.
- While the loan is `SUBMITTED`, an accepted document whose date has passed is `EXPIRED`. After that step the status no longer changes.

**Adding a file**

`POST /loans/{id}/files?type=IDENTITY_CARD` is a multipart request with one part, `file`. It returns the list above.

- PDF, PNG or JPG, up to 5 MB. Look at the first bytes of the file to find out what it is. The name and the content type come from the browser and can be wrong. Anything else, an empty file, or a document this loan does not need returns 400.
- There is one file for each document. A new one replaces the old one, gets a new `id`, and starts as `PENDING`.
- 409 when the document is already accepted, or when the loan is not `SUBMITTED`.

**Opening a file**

`GET /loans/{id}/files/{fileId}` returns the file itself. The page links to it and it opens in a new tab.

- `Content-Type` is what the first bytes said: `application/pdf`, `image/png` or `image/jpeg`. Never send back the type the browser gave. This way an HTML page with the name `id.pdf` cannot run in our site.
- `Content-Disposition` is `inline` with the file name. Build it with Spring's `ContentDisposition`, because the name comes from the user.

**Checking a file**

- `POST /loans/{id}/files/{fileId}/accept` with `{ "expiryDate": "2031-05-01" }`. The date is required for an identity card and cannot be in the past, otherwise 400. For the other documents it is `null`.
- `POST /loans/{id}/files/{fileId}/reject` with `{ "reason": "..." }`. 400 without a reason, up to 500 characters. The customer reads it.
- Both return the list. Both return 409 when the file is not `PENDING` or the loan is not `SUBMITTED`.
- 404 with "This file was replaced or does not exist." when the id is not there anymore. This is why every upload gets a new id: an officer cannot accept a file they did not see.

`POST /loans/{id}/documents` stays the step to `DOCUMENTS_CHECKED`. It returns 409 until every document is accepted, and the text names the ones that are missing.

**Who can do what**

| Endpoint | APPLICANT | OFFICER | APPROVER |
|----------|-----------|---------|----------|
| `GET /loans/{id}/files` and `/files/{fileId}` | own loans only | yes | yes |
| `POST /loans/{id}/files` | own loans only | no | no |
| `POST /loans/{id}/files/{fileId}/accept` and `/reject` | no | yes | no |

**Where the files are stored**

In Azure Blob Storage. The database only has the row in `loan_documents`. Nobody needs an Azure account for development: Azurite is the same storage on your own computer.

- Add Azurite to `docker-compose.yml`, with a volume so the files survive a restart. Image `mcr.microsoft.com/azure-storage/azurite`, port 10000, command `azurite-blob --blobHost 0.0.0.0 --location /data --skipApiVersionCheck`. Without the last option Azurite can refuse a newer version of the Java library.
- The library is `com.azure:azure-storage-blob`. The connection string is a setting with an environment variable, and its default is `UseDevelopmentStorage=true`, which means Azurite. A real connection string is a secret and never goes into the repository.
- Put it behind a small interface, for example `FileStorage` with `save`, `read` and `delete`. Tests use one that keeps the files in memory, so GitHub does not need Azurite.
- The container is private. Files are only reachable through the backend, which checks who is asking.
- Name a file in the storage after its `id`, never after the name the user gave it.
- The application also starts without Azurite. Create the container at the first upload. When the storage does not answer, return 503 with a text the user can read.

**The frontend is ready.** It shows the documents as soon as a loan has a `loanType`. Until then it works as before, with one difference: the customer can already choose a loan type, and today's backend ignores it.

**Where it goes in the backend**

- `SecurityConfig`: a rule for each new endpoint, see the table above. Everything it does not know is refused.
- `LoanController`: use `findFor`, so another person's loan is a 404. Also check that the file belongs to the loan in the address.
- `LoanService` and `JpaLoanRepositoryAdapter`: the loan type has to be saved with a new loan and read back. The column `loan_type` exists, but `save` always writes `PERSONAL` today.
- `LoanService.checkDocuments(checkService, loanType, documents)` exists already and does the check for the last step. Its `IncompleteDocumentsException` is not in `ApiExceptionHandler`, so it would be a 500 now. The list of what is missing is in `getMissingOrInvalidDocuments()`, with enum names. Write it for a person.
- `DocumentEntity` has most of the fields. It needs a new column for the content type, which allows `null` because there are rows already. `expiryDate` is an `Instant` there: save the last second of that day in UTC.
- One row for each loan and document type, with a unique constraint. When a file is replaced, delete the old row and flush before the new one is saved, or Hibernate inserts first and the constraint fails.
- Save the new file in the storage first, then the row, and delete the old file last. If saving the row fails, delete the new file.
- An officer who accepts a file while the customer replaces it gets the 404 above, not a 500.
- `spring.servlet.multipart.max-file-size=5MB` and `max-request-size=6MB`. A file that is too large returns 400 with a text.
- `DatabaseSeeder`: the sample documents have no file behind them. Save a small sample PDF for each one, and only log a warning when the storage does not run.
- Existing tests that call `/documents` need accepted documents first.
- Set item 5 to "Done", add the endpoints to "What exists today", and describe Azurite in the README.

**Not in this version:** a virus scan, more than one file for a document, and a message to the customer when a document is rejected.

**Done when** tests cover each loan type and its documents, an unknown type (400), a file that is not what its name says (400), an empty and a too large file (400), replacing a file and then accepting the old id (404), replacing an accepted file (409), accepting an identity card without a date and with one in the past (400), a date that passes before the last step, rejecting without a reason (400), the last step with a missing document (409) and with all of them, 403 for each role that may not do something, 404 for another person's loan and file, and the loan type and documents after a restart (`clearCache`).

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

## 7. Register

**Why:** only the demo users can sign in. A new customer cannot create an account.

`POST /register` creates an account and signs in with it:

```json
{ "username": "ana.pop", "password": "at least 8 characters" }
```

- It returns 201 with the same body as `POST /login`: `message`, `username` and `role`. It also starts a session with a new session id, in the same way.
- **The new user is always an `APPLICANT`.** A `role` in the body is ignored. Otherwise anybody could register as an approver and approve loans. Accounts for officers and approvers are not made here.
- `username` has 3 to 30 characters: lowercase letters, numbers, `.`, `_` and `-`. Only lowercase, so nobody can register as `Alice` next to `alice`. Anything else returns 400.
- `password` has at least 8 characters and at most 72 bytes in UTF-8, because BCrypt does not use more than that. Anything else returns 400.
- A username that exists returns 409 with "This username is already taken."
- The answers and the logs never contain the password or its hash.

**Where it goes in the backend**

- `AuthController` and `AuthService`, next to `login`. Move the part of `login` that starts the session into its own method and use it for both.
- The body is a record with only `username` and `password`. Do not read it into `UserEntity`.
- Hash the password with the `PasswordEncoder` that `login` uses.
- `SecurityConfig`: `POST /register` is `permitAll`, like `/login`.
- Two people can ask for the same name at the same moment. The database refuses the second one, and that has to be the 409 above, not a 500.
- Set item 7 to "Done", and add the endpoint to "What exists today" and the README.

**The frontend is ready.** The login page links to the register page. Until this endpoint exists, creating an account sends the user back to the login page.

**Not in this version:** an email address, a new password for people who forgot it, and a limit on how many accounts or sign-ins somebody can try. The limit is needed before the application is put online.

**Done when** tests cover a new account that can sign in and apply for a loan, a `role` of `APPROVER` in the body that is ignored, each wrong username and password (400), a password of 72 bytes and one of 73, a username that is taken (409), a new session id, and a password that is not saved as plain text.
