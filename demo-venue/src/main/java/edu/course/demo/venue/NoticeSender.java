package edu.course.demo.venue;

/** 场地登记的模拟通知接口：不发送真实邮件。 */
public interface NoticeSender {
    void send(String recipient, String message);
}
