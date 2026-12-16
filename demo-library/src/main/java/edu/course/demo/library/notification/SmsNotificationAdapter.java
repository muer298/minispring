package edu.course.demo.library.notification;

import java.util.Objects;

/** 适配器模式：把统一通知接口转换为第三方短信客户端接口。 */
public final class SmsNotificationAdapter implements NotificationSender {
    private final ThirdPartySmsClient client;

    public SmsNotificationAdapter(ThirdPartySmsClient client) {
        this.client = Objects.requireNonNull(client, "client");
    }

    @Override
    public void send(String recipient, String message) {
        client.transmitText(recipient, message);
    }
}
