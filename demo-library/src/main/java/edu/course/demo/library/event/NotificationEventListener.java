package edu.course.demo.library.event;

import edu.course.demo.library.notification.SmsNotificationAdapter;

import java.util.Objects;

/** 成功事件的通知观察者。 */
public final class NotificationEventListener implements LibraryEventListener {
    private final SmsNotificationAdapter sender;

    public NotificationEventListener(SmsNotificationAdapter sender) {
        this.sender = Objects.requireNonNull(sender, "sender");
    }

    @Override
    public void onEvent(LibraryEvent event) {
        sender.send(event.patronId(), event.detail());
    }
}
