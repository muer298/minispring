package edu.course.demo.library.command;

import edu.course.demo.library.api.LibraryOperations;

/**
 * 命令模式统一抽象（任务书「进阶选做 A」）：把一次借阅/归还请求封装成对象，
 * 使顺序执行器能够以同一种方式处理不同命令，并统一记录成功或失败。
 * <p>
 * 约束：命令只通过 {@link LibraryOperations} 公开接口发起请求，
 * 不直接修改 Book、不写存储、不复制 B 的业务规则。
 */
public interface LibraryCommand {

    /**
     * 通过业务接口执行本命令。
     *
     * @param operations 借还业务实现（真实实现或测试替身）
     * @return 业务层产生的凭证字符串
     */
    String execute(LibraryOperations operations);

    /** 命令摘要，用于执行失败的定位与记录。 */
    String summary();
}