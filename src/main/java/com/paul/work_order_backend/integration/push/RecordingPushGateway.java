package com.paul.work_order_backend.integration.push;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class RecordingPushGateway implements PushGateway {

    private static final Logger log = LoggerFactory.getLogger(RecordingPushGateway.class);
    private static final int MAX_RECORDS = 2000;

    private final Clock clock;
    private final ConcurrentLinkedDeque<PushDeliveryRecord> records = new ConcurrentLinkedDeque<>();

    public RecordingPushGateway(Clock clock) {
        this.clock = clock;
    }

    @Override
    public String mode() {
        return "MOCK";
    }

    @Override
    public PushSendResult send(PushMessage message) {
        PushDeliveryRecord rec = new PushDeliveryRecord(
                message.traceId(),
                message.eventId(),
                message.type(),
                message.ticketId(),
                message.userId(),
                message.deviceRowId(),
                message.deviceId(),
                message.bindingId(),
                "MOCK",
                PushOutcome.RECORDED,
                null,
                OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC)
        );
        records.addLast(rec);
        while (records.size() > MAX_RECORDS) {
            records.pollFirst();
        }
        log.info("PUSH_DELIVERY mode=MOCK outcome=RECORDED traceId={} eventId={} type={} ticketId={} userId={} deviceRowId={}",
                rec.traceId(), rec.eventId(), rec.type(), rec.ticketId(), rec.userId(), rec.deviceRowId());
        return new PushSendResult(PushOutcome.RECORDED, null);
    }

    public List<PushDeliveryRecord> snapshot() {
        return List.copyOf(records);
    }

    public void clear() {
        records.clear();
    }
}
