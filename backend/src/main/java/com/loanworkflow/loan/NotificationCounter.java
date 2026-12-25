package com.loanworkflow.loan;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Observer: counts one email and one SMS for every status change. It does what the
 * counters inside the naive engine do, so the two variants can be compared.
 * The counts are atomic, because status changes can arrive from many threads at once.
 */
public class NotificationCounter implements StatusListener {

    private final AtomicInteger emails = new AtomicInteger();
    private final AtomicInteger sms = new AtomicInteger();

    @Override
    public void onStatusChange(StatusChange change) {
        emails.incrementAndGet();
        sms.incrementAndGet();
    }

    public int emailsSent() {
        return emails.get();
    }

    public int smsSent() {
        return sms.get();
    }
}
