package edu.course.demo.library.notification;

import java.util.ArrayList;
import java.util.List;

/**
 * 可替换的第二种第三方短信实现：只在控制台打印并保存发送记录，不访问真实网络。
 * 用于 D12 演示“更换短信供应商而不修改借还业务和通知监听器”。
 */
public final class ConsoleSmsClient implements ThirdPartySmsClient {
    private final List<String> messages = new ArrayList<>();

    @Override
    public void transmitText(String mobile, String content) {
        String message = "[备用短信] " + mobile + " <- " + content;
        messages.add(message);
        System.out.println(message);
    }

    public List<String> messages() {
        return List.copyOf(messages);
    }
}
