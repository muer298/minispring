package edu.course.minispring.tests;

import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.annotation.Qualifier;
import edu.course.minispring.core.context.MiniApplicationContext;
import edu.course.minispring.core.exception.AmbiguousBeanException;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.exception.BeanTypeMismatchException;
import edu.course.minispring.core.exception.CircularDependencyException;
import edu.course.minispring.core.exception.DuplicateBeanDefinitionException;
import edu.course.minispring.core.exception.NoSuchBeanException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 成员 A：T01、T04—T07 与注册/查找异常测试。 */
class FrameworkCreationTest {

    public interface Greeter {
        String greet();
    }

    public static class Alpha implements Greeter {
        public Alpha() {
        }

        @Override
        public String greet() {
            return "alpha";
        }
    }

    public static class Dependency {
        public Dependency() {
        }
    }

    public static class Consumer {
        private final Dependency dependency;

        public Consumer(Dependency dependency) {
            this.dependency = dependency;
        }

        public Dependency dependency() {
            return dependency;
        }
    }

    public interface Tool {
    }

    public static class ToolA implements Tool {
        public ToolA() {
        }
    }

    public static class ToolB implements Tool {
        public ToolB() {
        }
    }

    public static class ToolUser {
        public ToolUser(Tool tool) {
        }
    }

    public static class QualifiedUser {
        private final Tool tool;

        public QualifiedUser(@Qualifier("toolB") Tool tool) {
            this.tool = tool;
        }

        public Tool tool() {
            return tool;
        }
    }

    public static class WrongTypeUser {
        public WrongTypeUser(@Qualifier("beta") Tool tool) {
        }
    }

    public static class CycleA {
        public CycleA(CycleB b) {
        }
    }

    public static class CycleB {
        public CycleB(CycleA a) {
        }
    }

    public static class RecoverBean {
        public RecoverBean() {
        }
    }

    public static class TwoConstructors {
        public TwoConstructors() {
        }

        public TwoConstructors(String value) {
        }
    }

    // T01
    @Test
    void registersAndLooksUpByNameAndInterface() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("alpha", Alpha.class, ScopeType.SINGLETON);
            ctx.register("beta", Dependency.class, ScopeType.SINGLETON);
            ctx.start();

            Object byName = ctx.getBean("alpha");
            Greeter byInterface = ctx.getBean(Greeter.class);
            assertInstanceOf(Alpha.class, byName);
            assertSame(byName, byInterface);
            assertEquals("alpha", byInterface.greet());
        }
    }

    // T04
    @Test
    void resolvesConstructorDependencyAndReusesSingleton() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("dependency", Dependency.class, ScopeType.SINGLETON);
            ctx.register("consumer", Consumer.class, ScopeType.SINGLETON);
            ctx.start();

            Consumer first = ctx.getBean(Consumer.class);
            Consumer second = (Consumer) ctx.getBean("consumer");
            assertSame(first, second);
            assertSame(ctx.getBean("dependency"), first.dependency());
        }
    }

    // T05
    @Test
    void reportsAmbiguityWithoutQualifier() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("toolA", ToolA.class, ScopeType.SINGLETON);
            ctx.register("toolB", ToolB.class, ScopeType.SINGLETON);
            ctx.register("toolUser", ToolUser.class, ScopeType.SINGLETON);
            ctx.start();

            AmbiguousBeanException error =
                    assertThrows(AmbiguousBeanException.class, () -> ctx.getBean(ToolUser.class));
            assertTrue(error.getMessage().contains("toolA"));
            assertTrue(error.getMessage().contains("toolB"));
        }
    }

    // T06
    @Test
    void qualifierSelectsExactNameAndRejectsBadNameOrType() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("toolA", ToolA.class, ScopeType.SINGLETON);
            ctx.register("toolB", ToolB.class, ScopeType.SINGLETON);
            ctx.register("beta", Dependency.class, ScopeType.SINGLETON);
            ctx.register("qualifiedUser", QualifiedUser.class, ScopeType.SINGLETON);
            ctx.register("wrongTypeUser", WrongTypeUser.class, ScopeType.SINGLETON);
            ctx.start();

            assertInstanceOf(ToolB.class, ctx.getBean(QualifiedUser.class).tool());
            assertThrows(NoSuchBeanException.class,
                    () -> registerAndGetQualifiedUserWithMissingName());
            assertThrows(BeanTypeMismatchException.class, () -> ctx.getBean(WrongTypeUser.class));
        }
    }

    // T07
    @Test
    void reportsFullCyclePathAndResetsCreationMarks() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("cycleA", CycleA.class, ScopeType.SINGLETON);
            ctx.register("cycleB", CycleB.class, ScopeType.SINGLETON);
            ctx.register("recover", RecoverBean.class, ScopeType.SINGLETON);
            ctx.start();

            CircularDependencyException error =
                    assertThrows(CircularDependencyException.class, () -> ctx.getBean(CycleA.class));
            assertTrue(error.getMessage().contains("cycleA -> cycleB -> cycleA"), error.getMessage());

            // 创建标记已复位：其他 Bean 仍能正常创建
            assertInstanceOf(RecoverBean.class, ctx.getBean(RecoverBean.class));
            assertThrows(CircularDependencyException.class, () -> ctx.getBean(CycleA.class));
        }
    }

    @Test
    void rejectsDuplicateNameMissingBeanAndMultipleConstructors() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("alpha", Alpha.class, ScopeType.SINGLETON);
            assertThrows(DuplicateBeanDefinitionException.class,
                    () -> ctx.register("alpha", Alpha.class, ScopeType.SINGLETON));
            ctx.register("twoConstructors", TwoConstructors.class, ScopeType.SINGLETON);
            ctx.start();

            assertThrows(NoSuchBeanException.class, () -> ctx.getBean("notRegistered"));
            assertThrows(BeanCreationException.class, () -> ctx.getBean(TwoConstructors.class));
        }
    }

    @Test
    void rejectsOperationsInWrongState() {
        MiniApplicationContext ctx = new MiniApplicationContext();
        ctx.register("alpha", Alpha.class, ScopeType.SINGLETON);
        assertThrows(IllegalStateException.class, () -> ctx.getBean("alpha"));
        ctx.start();
        assertThrows(IllegalStateException.class,
                () -> ctx.register("beta", Alpha.class, ScopeType.SINGLETON));
        ctx.close();
        ctx.close(); // 重复 close 不抛异常
        assertThrows(IllegalStateException.class, () -> ctx.getBean("alpha"));
    }

    private void registerAndGetQualifiedUserWithMissingName() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("toolA", ToolA.class, ScopeType.SINGLETON);
            ctx.register("missingNameUser", MissingNameUser.class, ScopeType.SINGLETON);
            ctx.start();
            ctx.getBean(MissingNameUser.class);
        }
    }

    public static class MissingNameUser {
        public MissingNameUser(@Qualifier("noSuchTool") Tool tool) {
        }
    }
}
