package com.paygateway.payment.exception;

import com.paygateway.common.PaymentStatus;

public class InvalidStateTransitionException extends RuntimeException {
    private final PaymentStatus from;
    private final PaymentStatus to;
    public InvalidStateTransitionException(PaymentStatus from, PaymentStatus to) {

        super("Inavalid state transition: "+ from + "->"+ to +". Payment cannot move to this state from its current " +
                "state." );
        this.from = from;
        this.to = to;
    }
    public PaymentStatus getFrom(){
        return  from;
    }
    public PaymentStatus getTo(){
        return to;
    }
}
