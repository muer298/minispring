package edu.course.demo.venue;

import java.util.ArrayList;
import java.util.List;

/**
 * 另一种通知实现，用于制造同类型多候选并验证 @Qualifier 精确选择。
 * 同样是内存模拟，不发送真实消息。
 */
public final class CampusNoticeSender implements NoticeSender {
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
