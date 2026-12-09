package edu.course.demo.library.notification;

import java.util.ArrayList;
import java.util.List;

/** 不访问网络的短信测试替身。 */
public final class RecordingSmsClient implements ThirdPartySmsClient {
    private final List<SmsMessage> messages = new ArrayList<>();

    @Override
    public void transmitText(String mobile, String content) {
        messages.add(new SmsMessage(mobile, content));
    }

    public List<SmsMessage> messages() {
        return List.copyOf(messages);
    }

    public record SmsMessage(String mobile, String content) {
    }
}
