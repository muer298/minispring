package edu.course.demo.library.api;

/**
 * B/C 约定的图书借还业务接口。B 负责真实实现；C 的 command 子系统只依赖本接口，
 * 通过替身（stub）先行开发与测试，D6 接真实实现。
 * <p>
 * 方法签名来源：项目分工 PDF 第 3 节「业务流程」。
 * 业务语义由 B 在业务实现里保证（状态校验、借期选择、失败不改状态）；
 * C 的命令层只关心参数传递和执行结果。
 */
public interface LibraryOperations {

    /**
     * 尝试借书。
     *
     * @param bookId    图书编号
     * @param patronId  借阅人编号
     * @param patronType 借阅人类型（如 STUDENT / TEACHER）
     * @return 成功 → 借阅凭证字符串；失败 → 业务层应抛出具体异常
     */
    String borrow(String bookId, String patronId, String patronType);

    /**
     * 尝试归还图书。
     *
     * @param bookId   图书编号
     * @param patronId 归还人编号
     * @return 成功 → 归还凭证字符串；失败 → 业务层应抛出具体异常
     */
    String returnBook(String bookId, String patronId);
}
