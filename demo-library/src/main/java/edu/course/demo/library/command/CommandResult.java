package edu.course.demo.library.command;

/**
 * 单次命令执行结果：{@link CommandExecutor} 顺序执行时为每条命令记录成功或失败。
 * <p>
 * 不可变记录对象，方便 Executor 批量返回并让调用方检查。
 */
public record CommandResult(int index, String commandSummary, boolean success, String output, Throwable error) {
    public boolean failed() {
        return !success;
    }
}
