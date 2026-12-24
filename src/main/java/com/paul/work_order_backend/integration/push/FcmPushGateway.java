package com.paul.work_order_backend.integration.push;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FcmPushGateway implements PushGateway {

    private static final Logger log = LoggerFactory.getLogger(FcmPushGateway.class);

    @FunctionalInterface
    public interface FcmSender {
        String send(Message message) throws FirebaseMessagingException;
    }

    private final FcmSender sender;

    public FcmPushGateway(FirebaseMessaging messaging) {
        this(messaging::send);
    }

    public FcmPushGateway(FcmSender sender) {
        this.sender = sender;
    }

    @Override
    public String mode() {
        return "FCM";
    }

    @Override
    public PushSendResult send(PushMessage message) {
        Message.Builder builder = Message.builder()
                .setToken(message.pushToken())
                .setNotification(Notification.builder()
                        .setTitle(message.title())
                        .setBody(message.body())
                        .build());
        if (message.data() != null && !message.data().isEmpty()) {
            builder.putAllData(message.data());
        }
        try {
            sender.send(builder.build());
            log.info("PUSH_DELIVERY mode=FCM outcome=PROVIDER_ACCEPTED traceId={} eventId={} type={} ticketId={} userId={} deviceRowId={}",
                    message.traceId(), message.eventId(), message.type(), message.ticketId(), message.userId(), message.deviceRowId());
            return new PushSendResult(PushOutcome.PROVIDER_ACCEPTED, null);
        } catch (FirebaseMessagingException ex) {
            MessagingErrorCode code = ex.getMessagingErrorCode();
            String codeName = code != null ? code.name() : "FCM_ERROR";
            if (code == MessagingErrorCode.UNREGISTERED) {
                log.warn("PUSH_DELIVERY mode=FCM outcome=UNREGISTERED traceId={} eventId={} type={} ticketId={} userId={} deviceRowId={} errorCode={}",
                        message.traceId(), message.eventId(), message.type(), message.ticketId(), message.userId(), message.deviceRowId(), codeName);
                return new PushSendResult(PushOutcome.UNREGISTERED, codeName);
            }
            log.warn("PUSH_DELIVERY mode=FCM outcome=FAILED traceId={} eventId={} type={} ticketId={} userId={} deviceRowId={} errorCode={}",
                    message.traceId(), message.eventId(), message.type(), message.ticketId(), message.userId(), message.deviceRowId(), codeName);
            return new PushSendResult(PushOutcome.FAILED, codeName);
        } catch (Exception ex) {
            String errName = ex.getClass().getSimpleName();
            log.warn("PUSH_DELIVERY mode=FCM outcome=FAILED traceId={} eventId={} type={} ticketId={} userId={} deviceRowId={} errorCode={}",
                    message.traceId(), message.eventId(), message.type(), message.ticketId(), message.userId(), message.deviceRowId(), errName);
            return new PushSendResult(PushOutcome.FAILED, errName);
        }
    }
}
