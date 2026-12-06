package edu.course.minispring.tests;

import edu.course.minispring.core.context.MiniApplicationContext;
import edu.course.minispring.core.exception.DuplicateBeanDefinitionException;
import edu.course.minispring.tests.scanned.ScannedDependency;
import edu.course.minispring.tests.scanned.ScannedService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 成员 A：进阶选做的限定目录扫描验证。 */
class ScannerTest {
    private static final String BASE_PACKAGE = "edu.course.minispring.tests.scanned";

    @BeforeEach
    void resetCounter() {
        ScannedService.initCount = 0;
    }

    @Test
    void scanAddsDefinitionsAndReusesNormalCreationFlow() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.scan(BASE_PACKAGE);
            // 扫描阶段不能实例化或执行 @Init
            assertEquals(0, ScannedService.initCount);
            ctx.start();

            ScannedService service = ctx.getBean(ScannedService.class);
            assertNotNull(service.dependency());
            assertInstanceOf(ScannedDependency.class, service.dependency());
            assertEquals(1, ScannedService.initCount);
            assertSame(service, ctx.getBean("scannedService"));
        }
    }

    @Test
    void duplicateScanIsReportedClearly() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.scan(BASE_PACKAGE);
            assertThrows(DuplicateBeanDefinitionException.class, () -> ctx.scan(BASE_PACKAGE));
        }
    }
}
