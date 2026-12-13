# Results

Taken on this machine. Run `python3 backend/measure/run_all.py` to repeat it.
Mode: full

Machine: Mac OS X aarch64, 12 cores, Java 27.0.1.0.3, max heap 8192 MB  
Settings: 5 runs per number, 10000 loans, 100000 for the large run, 16 threads for concurrency.  

## 1. Cyclomatic complexity

```
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/LoanWorkflowApplication.java
    1     3 lines  main
  total 1, max 1, avg 1.0, methods 1
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/approval/ApprovalException.java
    1     3 lines  ApprovalException
  total 1, max 1, avg 1.0, methods 1
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/approval/ApprovalRequest.java
    3     7 lines  ApprovalRequest
    2     3 lines  requiredApprovals
    5    14 lines  approve
    1     3 lines  approvals
    1     3 lines  isFullyApproved
  total 12, max 5, avg 2.4, methods 5
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/approval/User.java
    1     2 lines  User
  total 1, max 1, avg 1.0, methods 1
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/auth/AuthController.java
    1     2 lines  LoginRequest
    1     3 lines  AuthController
    4     9 lines  login
  total 6, max 4, avg 2.0, methods 3
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/auth/AuthService.java
    3     7 lines  checkLogin
    2     9 lines  hash
  total 5, max 3, avg 2.5, methods 2
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/config/ClockConfig.java
    1     3 lines  clock
  total 1, max 1, avg 1.0, methods 1
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/document/AutoLoanDocumentStrategy.java
    1     3 lines  supports
    1     7 lines  requiredDocuments
  total 2, max 1, avg 1.0, methods 2
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/document/BusinessLoanDocumentStrategy.java
    1     3 lines  supports
    3    11 lines  requiredDocuments
  total 4, max 3, avg 2.0, methods 2
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/document/DocumentCheckService.java
    2     6 lines  DocumentCheckService
    2     4 lines  DocumentCheckService
   10    47 lines  verifyDocuments
  total 14, max 10, avg 4.7, methods 3
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/document/DocumentRequirementRegistry.java
    1     3 lines  DocumentRequirementRegistry
    4    11 lines  findStrategy
    1     3 lines  requiredDocumentsFor
  total 6, max 4, avg 2.0, methods 3
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/document/IncompleteDocumentsException.java
    2     6 lines  IncompleteDocumentsException
    1     3 lines  IncompleteDocumentsException
    1     3 lines  getMissingOrInvalidDocuments
  total 4, max 2, avg 1.3, methods 3
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/document/MortgageDocumentStrategy.java
    1     3 lines  supports
    1     8 lines  requiredDocuments
  total 2, max 1, avg 1.0, methods 2
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/document/PersonalLoanDocumentStrategy.java
    1     3 lines  supports
    3     7 lines  requiredDocuments
  total 4, max 3, avg 2.0, methods 2
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/loan/ApiExceptionHandler.java
    1     3 lines  badRequest
    1     3 lines  conflict
    1     3 lines  error
  total 3, max 1, avg 1.0, methods 3
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/loan/InMemoryLoanRepository.java
    1     5 lines  save
    1     3 lines  findById
  total 2, max 1, avg 1.0, methods 2
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/loan/InvalidTransitionException.java
    1     3 lines  InvalidTransitionException
  total 1, max 1, avg 1.0, methods 1
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/loan/LoanApplication.java
    1     3 lines  LoanApplication
    1     3 lines  LoanApplication
    1     3 lines  status
    1     3 lines  history
    1     3 lines  addListener
    2    10 lines  moveTo
  total 7, max 2, avg 1.2, methods 6
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/loan/LoanController.java
    1     2 lines  CreateLoanRequest
    1     2 lines  ApproveRequest
    1     3 lines  LoanController
    1     4 lines  create
    1     3 lines  get
    1     3 lines  checkDocuments
    1     4 lines  score
    1     3 lines  approve
    1     3 lines  disburse
    1     3 lines  hold
    1     3 lines  schedule
  total 11, max 1, avg 1.0, methods 11
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/loan/LoanResponse.java
    1     2 lines  LoanResponse
  total 1, max 1, avg 1.0, methods 1
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/loan/LoanService.java
    1     6 lines  LoanService
    1     3 lines  loan
    1     3 lines  amount
    1     3 lines  scoreResult
    1     3 lines  checkDocuments
    1     4 lines  checkDocuments
    2     7 lines  score
    3     9 lines  approve
    1     4 lines  disburse
    1     3 lines  hold
    4     7 lines  repaymentSchedule
  total 17, max 4, avg 1.5, methods 11
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/loan/LoanStatus.java
    9    12 lines  allowedNext
    1     3 lines  canMoveTo
    1     3 lines  isTerminal
  total 11, max 9, avg 3.7, methods 3
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/loan/NotificationCounter.java
    1     4 lines  onStatusChange
    1     3 lines  emailsSent
    1     3 lines  smsSent
  total 3, max 1, avg 1.0, methods 3
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/loan/PatternsLoanEngine.java
    1     3 lines  PatternsLoanEngine
    1     3 lines  notificationsSent
    5     9 lines  create
    1     3 lines  get
    1     5 lines  checkDocuments
    1     6 lines  score
    3     8 lines  approve
    1     5 lines  disburse
    1     5 lines  hold
    3     6 lines  schedule
    5     8 lines  strategyFor
    1     4 lines  find
    1     3 lines  toResponse
  total 25, max 5, avg 1.9, methods 13
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/loan/ScoreResponse.java
    1     2 lines  ScoreResponse
  total 1, max 1, avg 1.0, methods 1
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/loan/StatusChange.java
    1     2 lines  StatusChange
  total 1, max 1, avg 1.0, methods 1
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/naive/NaiveLoanEngine.java
    1     5 lines  resetForMeasurement
    1     3 lines  notificationsCounted
    5    11 lines  create
    1     3 lines  get
    2    11 lines  checkDocuments
   16    50 lines  score
    8    23 lines  approve
    2    14 lines  disburse
    2    11 lines  hold
   18    53 lines  schedule
    1     4 lines  notifyAll
    1     4 lines  changeStatus
    1     6 lines  history
    9    21 lines  requiredDocuments
   11    36 lines  verifyDocuments
    2     7 lines  find
    2     4 lines  response
  total 83, max 18, avg 4.9, methods 17
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/persistence/entity/ApprovalRecordEntity.java
    1     2 lines  ApprovalRecordEntity
    1     5 lines  ApprovalRecordEntity
    3     8 lines  prePersist
    1     3 lines  getId
    1     3 lines  setId
    1     3 lines  getLoanApplication
    1     3 lines  setLoanApplication
    1     3 lines  getApproverName
    1     3 lines  setApproverName
    1     3 lines  getSequenceNumber
    1     3 lines  setSequenceNumber
    1     3 lines  getApprovedAt
    1     3 lines  setApprovedAt
  total 15, max 3, avg 1.2, methods 13
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/persistence/entity/DocumentEntity.java
    1     2 lines  DocumentEntity
    1     5 lines  DocumentEntity
    4    11 lines  prePersist
    1     3 lines  getId
    1     3 lines  setId
    1     3 lines  getLoanApplication
    1     3 lines  setLoanApplication
    1     3 lines  getDocumentType
    1     3 lines  setDocumentType
    1     3 lines  getStatus
    1     3 lines  setStatus
    1     3 lines  getFileName
    1     3 lines  setFileName
    1     3 lines  getFileHash
    1     3 lines  setFileHash
    1     3 lines  getUploadedAt
    1     3 lines  setUploadedAt
    1     3 lines  getVerifiedAt
    1     3 lines  setVerifiedAt
    1     3 lines  getExpiryDate
    1     3 lines  setExpiryDate
    1     3 lines  getVerifiedBy
    1     3 lines  setVerifiedBy
    1     3 lines  getRejectionReason
    1     3 lines  setRejectionReason
  total 28, max 4, avg 1.1, methods 25
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/persistence/entity/LoanApplicationEntity.java
    1     2 lines  LoanApplicationEntity
    2     6 lines  LoanApplicationEntity
    1     3 lines  LoanApplicationEntity
    7    21 lines  prePersist
    1     3 lines  preUpdate
    1     4 lines  addDocument
    1     4 lines  addApproval
    1     4 lines  addStatusChange
    1     3 lines  getId
    1     3 lines  setId
    1     3 lines  getApplicantUsername
    1     3 lines  setApplicantUsername
    1     3 lines  getAmount
    1     3 lines  setAmount
    1     3 lines  getCurrency
    1     3 lines  setCurrency
    1     3 lines  getLoanType
    1     3 lines  setLoanType
    1     3 lines  getStatus
    1     3 lines  setStatus
    1     3 lines  getCreatedAt
    1     3 lines  setCreatedAt
    1     3 lines  getUpdatedAt
    1     3 lines  setUpdatedAt
    1     3 lines  getDocuments
    1     3 lines  setDocuments
    1     3 lines  getApprovals
    1     3 lines  setApprovals
    1     3 lines  getStatusHistory
    1     3 lines  setStatusHistory
  total 37, max 7, avg 1.2, methods 30
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/persistence/entity/StatusChangeEntity.java
    1     2 lines  StatusChangeEntity
    1     6 lines  StatusChangeEntity
    2     5 lines  prePersist
    1     3 lines  getId
    1     3 lines  setId
    1     3 lines  getLoanApplication
    1     3 lines  setLoanApplication
    1     3 lines  getFromStatus
    1     3 lines  setFromStatus
    1     3 lines  getToStatus
    1     3 lines  setToStatus
    1     3 lines  getChangedAt
    1     3 lines  setChangedAt
    1     3 lines  getReason
    1     3 lines  setReason
  total 16, max 2, avg 1.1, methods 15
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/persistence/entity/UserEntity.java
    1     2 lines  UserEntity
    1     5 lines  UserEntity
    3     8 lines  prePersist
    1     3 lines  getId
    1     3 lines  setId
    1     3 lines  getUsername
    1     3 lines  setUsername
    1     3 lines  getPasswordHash
    1     3 lines  setPasswordHash
    1     3 lines  getRole
    1     3 lines  setRole
    1     3 lines  getCreatedAt
    1     3 lines  setCreatedAt
  total 15, max 3, avg 1.2, methods 13
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/repayment/AnnuityStrategy.java
    3    18 lines  schedule
    2     9 lines  payment
  total 5, max 3, avg 2.5, methods 2
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/repayment/BulletStrategy.java
    4    13 lines  schedule
  total 4, max 4, avg 4.0, methods 1
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/repayment/FixedPrincipalStrategy.java
    3    14 lines  schedule
  total 3, max 3, avg 3.0, methods 1
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/repayment/Installment.java
    1     2 lines  Installment
  total 1, max 1, avg 1.0, methods 1
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/scoring/CreditProfile.java
    7    14 lines  CreditProfile
  total 7, max 7, avg 7.0, methods 1
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/scoring/RuleBasedScoringStrategy.java
    4    21 lines  score
    3     9 lines  riskFor
  total 7, max 4, avg 3.5, methods 2
/Users/mciochina/Desktop/master-measure/backend/src/main/java/com/loanworkflow/scoring/ScoreResult.java
    1     2 lines  ScoreResult
  total 1, max 1, avg 1.0, methods 1
```

## 3. Code size

| Group | Files | Lines | Lines of code | Largest file (lines of code) |
|---|---|---|---|---|
| patterns | 25 | 685 | 514 | PatternsLoanEngine.java (101) |
| naive | 1 | 290 | 261 | NaiveLoanEngine.java (261) |
| shared | 6 | 171 | 114 | LoanController.java (61) |
| document rules | 11 | 418 | 292 | DocumentCheckService.java (74) |
| excluded | 13 | 861 | 656 | LoanApplicationEntity.java (165) |

shared: used by both variants ( ApiExceptionHandler.java, LoanController.java, LoanEngine.java, LoanResponse.java, LoanWorkflowApplication.java, ScoreResponse.java ).
document rules: patterns (10 files) and naive (one block inside its engine) together; not counted for either side.
excluded: persistence and auth, not part of the comparison.

## 4. Correctness

The same HTTP tests on both variants: all passed (0 tests run in `EngineContractTest`).

## 5. Concurrency

10000 loans go through the full flow at the same time on 16 threads. Afterwards every loan must be in the last status, and the notification counters must add up: 5 per loan in both variants.

| Variant | Loans done | Wrong status | Errors | Time (ms) | Notifications counted | Expected |
|---|---|---|---|---|---|---|
| patterns | 10000 | 0 | 0 | 80 | 50000 | 50000 |
| naive | 10000 | 0 | 0 | 55 | 33838 | 50000 |

## 6. Response time

One thread, 10000 loans through the full flow, after a warm-up. Each run is timed on its own. Time per loan, in microseconds.

| Variant | Mean | Median | Slowest run | Fastest run |
|---|---|---|---|---|
| patterns | 1.7 | 1.7 | 1.9 | 1.4 |
| naive | 1.8 | 1.7 | 2.2 | 1.6 |

## 7. Memory

Heap in use before and after 10000 loans are created (create only), after a garbage collection each time. The median of 5 runs, in KB per loan.

| Variant | Heap before (MB) | Heap after (MB) | KB per loan |
|---|---|---|---|
| patterns | 23.4 | 27.6 | 0.43 |
| naive | 10.6 | 13.2 | 0.26 |

## 8. Scalability

The same flow with 10000 and 100000 loans. If time per loan stays the same, the cost grows in step with the data.

| Variant | Loans | Total (ms) | Per loan (us) |
|---|---|---|---|
| patterns | 10000 | 7 | 0.7 |
| patterns | 100000 | 106 | 1.1 |
| naive | 10000 | 13 | 1.4 |
| naive | 100000 | 139 | 1.4 |

## Charts

![chart-concurrency-counter](chart-concurrency-counter.png)
![chart-concurrency-time](chart-concurrency-time.png)
![chart-memory](chart-memory.png)
![chart-scalability](chart-scalability.png)
![chart-size](chart-size.png)
![chart-time](chart-time.png)
