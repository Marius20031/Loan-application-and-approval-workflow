# Loan Application and Approval Workflow

A long-term project that models the full lifecycle of a loan:

application -> document check -> credit scoring -> approval -> disbursement -> repayment schedule

## Goals
- **Workflow / state machine**: a loan moves through well-defined states, and only valid transitions are allowed.
- **Financial math**: repayment schedules using both *annuity* (equal installments) and *fixed-principal* (equal principal, decreasing interest) methods.
- **Role-based approvals**: users have roles (applicant, officer, approver) and large loans require the *four-eyes principle* (two different people must approve).

## Backend features
Java 21 + Spring Boot (Maven), in `backend/`.

- **Login**: `POST /login` checks a username and password, starts a session (a cookie) and returns the username and role, or 401. `GET /me` returns who is signed in and `POST /logout` ends the session. Every other endpoint needs a session, and the role decides which steps are allowed. Demo users: `alice` (APPLICANT), `bob` (OFFICER), `carol` and `dan` (APPROVER), all with password `password123`; `marius`, `bogdan` and `cosmin` (APPROVER), `func` (OFFICER), and `user`, `mihai` and `andrei` (APPLICANT), each with their own name as password.
- **Register**: `POST /register` creates a customer account (always an APPLICANT) and signs in with it. The username has 3 to 30 characters (lowercase letters, numbers, `.`, `_`, `-`) and the password 8 to 72 bytes. A username that exists returns 409.
- **Create and read a loan**: `POST /loans` takes an amount, saves the loan for the signed-in customer and returns 201 with an id and status `SUBMITTED`. `GET /loans/{id}` returns it, or 404. A missing amount or an amount <= 0 returns 400. Customers only see their own loans.
- **Loan flow over HTTP**: `POST /loans/{id}/documents`, `POST /loans/{id}/score` (body: income, debt, years employed, missed payments; HIGH risk is rejected), `POST /loans/{id}/approve`, `POST /loans/{id}/reject` (body: reason), `POST /loans/{id}/disburse`. A step in the wrong order returns 409.
- **Loan types and documents**: `POST /loans` takes a `loanType` (PERSONAL, AUTO, MORTGAGE or BUSINESS). `GET /loans/{id}/files` lists the documents the loan needs. The customer adds a PDF, PNG or JPG (up to 5 MB) with `POST /loans/{id}/files?type=...`, an officer accepts or rejects it, and `POST /loans/{id}/documents` only works when every document is accepted. The files are kept in Azure Blob Storage (Azurite on a computer: `docker compose up -d`), the database only has the row about each file. A real connection string goes into `STORAGE_CONNECTION_STRING`.
- **Repayments**: `POST /loans/{id}/disburse` takes the terms (`method`, `rate`, `months`) and saves them. `GET /loans/{id}/payments` lists one payment for each month (`PAID`, `OPEN` or `OVERDUE`), and `POST /loans/{id}/payments` with a `number` pays the next one, in order. The last payment closes the loan. The demo data has a loan with a late payment.
- **Repayment schedule**: `GET /loans/{id}/schedule?method=annuity|fixed-principal&rate=12&months=12` for an approved loan.
- **Loan status state machine**: a loan moves SUBMITTED -> DOCUMENTS_CHECKED -> SCORED -> APPROVED -> DISBURSED -> REPAYING -> CLOSED. It can be rejected before approval. Invalid moves throw an exception.
- **Status history and listeners**: every change is recorded with the old status, the new status and the time. Listeners are notified after each change.
- **Repayment schedules**: annuity (equal installments) and fixed-principal (equal principal, decreasing payments). The last balance is 0.
- **Credit scoring**: score from 300 to 850 based on debt-to-income ratio, years employed and missed payments. Risk is LOW, MEDIUM or HIGH.
- **Four-eyes approval**: loans up to 10,000 need 1 approval, larger loans need 2 different approvers. Only approvers can approve, never the applicant, never twice.
- **LoanService**: one entry point that runs the flow: check documents, score (HIGH risk is rejected), approve, disburse, get the repayment schedule.

## Run and test
```
cd backend
mvn spring-boot:run
mvn test
```

### Database setup
The application uses **PostgreSQL**. The automated tests use a separate in-memory H2 database, so they run without Docker.

1. Start Docker Desktop, then the database and the file storage (Azurite): `docker compose up -d`
2. Start the backend: `cd backend && mvn spring-boot:run`
3. Look at the data: `docker exec loan-postgres psql -U loanuser -d loandb -c "select username, role from users;"`
4. Delete all the data: `docker compose down -v`

On the first start the backend creates the tables and adds the demo users and some demo loans.
The database settings can be changed with `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER` and `DB_PASSWORD`.

## Structure
- `backend/` - Spring Boot backend (API and business logic)
- `frontend/` - Angular web client (see `frontend/README.md`)
- `docs/` - requirements, mockups, architecture diagrams, tech stack, changelog

## Team
Ciochina Marius, Savu Bogdan, Croitoriu Cosmin Mircea
