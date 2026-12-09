package edu.course.demo.library.command;

import edu.course.demo.library.api.LibraryOperations;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 内存顺序命令执行器：按入队顺序逐条执行 {@link LibraryCommand}。
 * <p>
 * 关键行为（任务书「进阶选做 A」）：
 * <ul>
 *   <li>单线程顺序执行，不并发、不撤销、不回滚</li>
 *   <li>某条命令失败 → 记录失败结果，但继续执行下一条（失败继续）</li>
 *   <li>以统一抽象 {@link LibraryCommand} 处理借书与归还，不区分类型</li>
 *   <li>只依赖 {@link LibraryOperations} 接口，不依赖具体业务实现，也不直接改数据</li>
 * </ul>
 * 设计模式：Command + 调用者（Invoker）。
 */
public final class CommandExecutor {
    private final LibraryOperations operations;

    public CommandExecutor(LibraryOperations operations) {
        this.operations = Objects.requireNonNull(operations, "LibraryOperations 不能为 null");
    }

    /**
     * 依次执行命令队列。
     *
     * @param commands 待执行命令，按列表顺序执行；null 视为空队列
     * @return 与输入顺序一一对应的执行结果
     */
    public List<CommandResult> execute(List<? extends LibraryCommand> commands) {
        List<CommandResult> results = new ArrayList<>();
        if (commands == null) {
            return results;
        }
        int index = 0;
        for (LibraryCommand command : commands) {
            results.add(run(index++, command));
        }
        return results;
    }

    private CommandResult run(int index, LibraryCommand command) {
        try {
            String output = command.execute(operations);
            return new CommandResult(index, command.summary(), true, output, null);
        } catch (Throwable t) {
            // 失败记录后继续下一条，不中断整个队列
            return new CommandResult(index, command.summary(), false, null, t);
        }
    }
}