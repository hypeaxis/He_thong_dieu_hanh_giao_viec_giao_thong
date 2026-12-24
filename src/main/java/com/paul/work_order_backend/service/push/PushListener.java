package com.paul.work_order_backend.service.push;

import com.paul.work_order_backend.integration.push.PushIntent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class PushListener {

    private final PushDispatcher dispatcher;

    public PushListener(PushDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPushIntent(PushIntent intent) {
        dispatcher.dispatchAfterCommit(intent);
    }
}
