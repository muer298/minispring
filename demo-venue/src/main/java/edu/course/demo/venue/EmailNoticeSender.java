package edu.course.demo.venue;

import java.util.ArrayList;
import java.util.List;

/** 邮件通知测试替身：记录接收者、内容与调用次数。 */
public final class EmailNoticeSender implements NoticeSender {
    private final List<SentNotice> sent = new ArrayList<>();

    @Override
    public void send(String recipient, String message) {
        sent.add(new SentNotice(recipient, message));
    }

    public List<SentNotice> getSentNotices() {
        return List.copyOf(sent);
    }

    public record SentNotice(String recipient, String message) {
    }
}
