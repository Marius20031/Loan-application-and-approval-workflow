package com.loanworkflow.persistence.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** A payment that was made. Only these are saved: the rest of the schedule is calculated. */
@Entity
@Table(
        name = "loan_payments",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_loan_payment_number", columnNames = {"loan_id", "payment_number"})
        }
)
public class LoanPaymentEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "loan_id", nullable = false)
    private LoanApplicationEntity loanApplication;

    @Column(name = "payment_number", nullable = false)
    private int number;

    @Column(name = "paid_at", nullable = false)
    private Instant paidAt;

    public LoanPaymentEntity() {
    }

    public LoanPaymentEntity(int number, Instant paidAt) {
        this.number = number;
        this.paidAt = paidAt;
    }

    @PrePersist
    public void prePersist() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }

    public String getId() {
        return id;
    }

    public LoanApplicationEntity getLoanApplication() {
        return loanApplication;
    }

    public void setLoanApplication(LoanApplicationEntity loanApplication) {
        this.loanApplication = loanApplication;
    }

    public int getNumber() {
        return number;
    }

    public Instant getPaidAt() {
        return paidAt;
    }
}
