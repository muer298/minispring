package edu.course.minispring.tests;

import edu.course.demo.library.LibraryApplication;
import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.command.BorrowCommand;
import edu.course.demo.library.command.CommandExecutor;
import edu.course.demo.library.command.CommandResult;
import edu.course.demo.library.command.LibraryCommand;
import edu.course.demo.library.command.ReturnCommand;
import edu.course.demo.library.model.Book;
import edu.course.demo.library.repository.InMemoryBookRepository;
import edu.course.minispring.core.context.MiniApplicationContext;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C 负责：命令队列（任务书「进阶选做 A」）。
 * 命令只通过 LibraryOperations 公开接口执行，不直接改 Book 或存储。
 */
class CommandQueueTest {

    @Test
    void borrowAndReturnCommandsExecuteInEnqueueOrder() {
        RecordingOps ops = new RecordingOps();
        CommandExecutor executor = new CommandExecutor(ops);

        List<LibraryCommand> queue = List.of(
                new BorrowCommand("B001", "S01", "STUDENT"),
                new BorrowCommand("B002", "S01", "STUDENT"),
                new ReturnCommand("B001", "S01"));

        List<CommandResult> results = executor.execute(queue);

        assertEquals(3, results.size());
        assertTrue(results.stream().allMatch(CommandResult::success), "三条命令都应成功");
        assertEquals("BORROW B001 S01 STUDENT", results.get(0).output());
        assertEquals("BORROW B002 S01 STUDENT", results.get(1).output());
        assertEquals("RETURN B001 S01", results.get(2).output());

        // 执行顺序与入队顺序完全一致，借还混合也按队列顺序
        assertEquals(List.of(
                "borrow(B001,S01,STUDENT)",
                "borrow(B002,S01,STUDENT)",
                "return(B001,S01)"), ops.calls);
    }

    @Test
    void failedCommandDoesNotBlockSubsequent() {
        LibraryOperations ops = new LibraryOperations() {
            @Override
            public String borrow(String bookId, String patronId, String patronType) {
                if ("BAD".equals(bookId)) {
                    throw new IllegalStateException("book not found");
                }
                return "OK:" + bookId;
            }

            @Override
            public String returnBook(String bookId, String patronId) {
                return "RETURN OK:" + bookId;
            }
        };

        CommandExecutor executor = new CommandExecutor(ops);
        List<CommandResult> results = executor.execute(List.of(
                new BorrowCommand("BAD", "S01", "STUDENT"),
                new BorrowCommand("GOOD", "S01", "STUDENT"),
                new ReturnCommand("GOOD", "S01")));

        assertEquals(3, results.size());
        assertFalse(results.get(0).success(), "第一条失败");
        assertTrue(results.get(0).error() != null);
        assertTrue(results.get(0).error().getMessage().contains("book not found"));
        assertTrue(results.get(1).success(), "失败后继续执行");
        assertTrue(results.get(2).success(), "失败后继续执行");
    }

    @Test
    void allFailedCommandsAreRecorded() {
        LibraryOperations ops = new LibraryOperations() {
            @Override
            public String borrow(String bookId, String patronId, String patronType) {
                throw new RuntimeException("all broken");
            }

            @Override
            public String returnBook(String bookId, String patronId) {
                throw new RuntimeException("also broken");
            }
        };

        CommandExecutor executor = new CommandExecutor(ops);
        List<CommandResult> results = executor.execute(List.of(
                new BorrowCommand("X", "Y", "Z"),
                new ReturnCommand("X", "Y")));

        assertEquals(2, results.size());
        assertTrue(results.stream().noneMatch(CommandResult::success));
        assertTrue(results.stream().allMatch(r -> r.error() != null));
    }

    @Test
    void emptyQueueProducesNoResult() {
        RecordingOps ops = new RecordingOps();
        CommandExecutor executor = new CommandExecutor(ops);

        assertTrue(executor.execute(List.of()).isEmpty());
        assertTrue(executor.execute(null).isEmpty());
        assertTrue(ops.calls.isEmpty());
    }

    @Test
    void resultIndexMatchesQueuePosition() {
        RecordingOps ops = new RecordingOps();
        CommandExecutor executor = new CommandExecutor(ops);

        List<CommandResult> results = executor.execute(List.of(
                new BorrowCommand("B001", "S01", "STUDENT"),
                new ReturnCommand("B001", "S01")));

        assertEquals(0, results.get(0).index());
        assertEquals(1, results.get(1).index());
        assertTrue(results.get(0).commandSummary().startsWith("BorrowCommand"));
        assertTrue(results.get(1).commandSummary().startsWith("ReturnCommand"));
    }

    // ========== D6：命令队列接 B 的真实借还接口 ==========

    @Test
    void commandQueueDrivesRealLibraryService() {
        try (MiniApplicationContext context = LibraryApplication.createContext()) {
            InMemoryBookRepository books = context.getBean(InMemoryBookRepository.class);
            books.save(new Book("B-301", "命令队列里的设计模式"));

            CommandExecutor executor = new CommandExecutor(context.getBean(LibraryOperations.class));
            List<CommandResult> results = executor.execute(List.of(
                    new BorrowCommand("B-301", "13700000000", "STUDENT"),
                    new ReturnCommand("B-301", "13700000000")));

            assertEquals(2, results.size());
            assertTrue(results.stream().allMatch(CommandResult::success), "真实业务下借还都应成功");
            assertTrue(results.get(0).output().startsWith("BORROWED:B-301"));
            assertTrue(results.get(1).output().startsWith("RETURNED:B-301"));
        }
    }

    // ========== 测试替身 ==========

    private static class RecordingOps implements LibraryOperations {
        final List<String> calls = new ArrayList<>();

        @Override
        public String borrow(String bookId, String patronId, String patronType) {
            calls.add("borrow(" + bookId + "," + patronId + "," + patronType + ")");
            return "BORROW " + bookId + " " + patronId + " " + patronType;
        }

        @Override
        public String returnBook(String bookId, String patronId) {
            calls.add("return(" + bookId + "," + patronId + ")");
            return "RETURN " + bookId + " " + patronId;
        }
    }
}