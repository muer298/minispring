package edu.course.demo.library.notification;

/** 假想第三方短信接口，方法名与本项目通知接口不同。 */
public interface ThirdPartySmsClient {
    void transmitText(String mobile, String content);
}
