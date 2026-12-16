# 成员 B 第一周任务说明

本文记录成员 B 在 D1—D7 完成的代码、设计决策、测试证据和与 A/C 的交接边界。当前 `b` 分支已包含 C 的正式实现，并补充了 B 图书业务到 C 代理与 Metrics 的真实集成证据。

## 1. 第一周完成范围

| 日程 | 计划任务 | 当前代码证据 |
|---|---|---|
| D1 | 冻结 Scope、Lifecycle、借还接口与状态规则 | `core.spi.ScopeManager`、`LifecycleManager`、`ManagedBean`；`LibraryOperations` |
| D2 | Scope 基础；图书数据、策略、存储 | `DefaultScopeManager`；`model`、`repository`、`strategy` 包 |
| D3 | Init 与单例对象管理；状态和模板借阅 | `DefaultLifecycleManager`；`state`、`service` 包 |
| D4 | 向真实容器交付作用域和初始化 | `BootstrapComponents` 默认装配 B 的两个真实实现；`ScopeLifecycleTest` |
| D5 | Destroy、逆序清理；归还、事件、通知、审计、短信 | `DefaultLifecycleManager.destroyAll()`；`event`、`notification` 包 |
| D6 | 图书业务接入真实容器；覆盖 T15—T18 | `LibraryApplication`、`LibraryIntegrationTest`、`LibraryServiceTest` |
| D7 | 全量回归并记录结果 | JDK 21 下执行 `mvn clean verify`，46 个测试全部通过 |

## 2. 作用域与对象管理

真实实现位于：

- `minispring-core/.../scope/DefaultScopeManager.java`
- `minispring-core/.../spi/ManagedBean.java`

`DefaultBeanFactory` 创建 Bean 时先调用 `lookup`。未命中后由 A 创建目标对象、由 B 初始化、由 C 的代理组件生成对外对象，最后 B 接收完整的 `ManagedBean`：

```java
new ManagedBean(name, target, external, scope)
```

这里必须同时保存两个引用：

- `target` 是原始对象，生命周期管理器在关闭时对它执行 `@Destroy`；
- `external` 是容器返回和注入的对象，后续可能是 C 生成的 JDK 代理。

singleton 使用 `LinkedHashMap<String, ManagedBean>` 保存，因而同一名称后续总是返回同一个 `external`。prototype 的 `store` 是 no-op，每次获取都会重新创建、初始化和增强。缓存只在完整的“创建 → 初始化 → 代理”成功后写入，因此失败对象不会污染单例缓存。

额外防护包括：缓存键必须和 `ManagedBean.name()` 一致；已存在的 singleton 不允许被静默覆盖；`clear()` 在容器关闭后移除全部对外引用。

## 3. 初始化与销毁

真实实现位于 `minispring-core/.../lifecycle/DefaultLifecycleManager.java`。

### 初始化规则

1. 查找 `@Init` 和 `@Destroy`；
2. 回调必须是 `public`、非静态、无参数、返回 `void`；
3. 每种回调最多一个；
4. 先执行 `@Init`；
5. 只有初始化成功的 singleton 才加入清理序列。

prototype 同样会执行 `@Init`，但不进入容器的自动销毁序列。

### 代理失败恢复

初始化成功后，如果后续代理创建失败，A 会调用：

```java
lifecycleManager.onCreationFailed(target, definition);
```

B 根据 Bean 名称和目标对象身份移除对应跟踪项，并对已经成功初始化的目标执行一次回滚销毁，防止资源泄漏。

### 逆序清理

`destroyAll()` 复制成功初始化顺序，再从末尾向前执行 `@Destroy`。清理序列会在执行回调前先清空，保证重复关闭不会重复销毁。某个销毁回调失败时，异常先被收集，其他 Bean 仍继续清理；全部完成后抛出第一个异常，其余异常作为 suppressed exceptions 保留。

## 4. 图书借还业务

公开入口是 `LibraryOperations`，实现是 `DefaultLibraryService`：

```java
String borrow(String bookId, String patronId, String patronType);
String returnBook(String bookId, String patronId);
```

C 的命令队列只需要依赖这个接口，不需要访问 Book、仓储或 B 的业务规则。

### 借阅流程

`BorrowOperation` 的执行顺序为：

1. 校验参数并从 `InMemoryBookRepository` 加载图书；
2. `PatronType.parse` 解析学生或教师；
3. `LoanPolicyResolver` 选择 14 天或 30 天策略；
4. 当前 `BookState` 判断是否允许借阅并迁移为 `BORROWED`；
5. 写入 `LoanRecord`；
6. 同步发布 `BORROWED` 成功事件；
7. 审计监听器记录事件，通知监听器通过短信适配器记录模拟短信；
8. 返回包含应还日期的借阅凭证。

### 归还流程

`ReturnOperation` 先查找该图书与借阅人的有效记录，再由 `BorrowedState` 校验当前借阅人，迁移为 `AVAILABLE`，补充归还日期，最后发布 `RETURNED` 事件。未借出的图书、错误借阅人或重复归还都会在成功事件之前被拒绝。

### 失败无副作用

测试重点验证：第二个人重复借阅已经借出的图书时，图书仍属于原借阅人，借阅记录数量不变，审计事件和短信数量也不变。归还失败同样不会产生成功事件。

## 5. B 负责的五种模式/思想

| 模式 | 具体实现 | 可观察证据 |
|---|---|---|
| 框架策略 | `ScopeManager` / `DefaultScopeManager` | singleton 身份相同，prototype 每次新建 |
| 业务策略 | `LoanPolicy`、`StudentLoanPolicy`、`TeacherLoanPolicy` | 学生 14 天、教师 30 天 |
| 状态模式 | `BookState`、`AvailableState`、`BorrowedState` | 状态对象决定借阅/归还是否合法并完成迁移 |
| 模板方法 | `LibraryOperationTemplate` 与两个操作子类 | 父类固定加载、扩展、发事件骨架；子类实现真实扩展点 |
| 观察者 | `SynchronousEventPublisher` 与两个监听器 | 一次成功操作产生审计和通知两类同步响应 |
| 适配器 | `SmsNotificationAdapter` | 把 `NotificationSender.send` 转换为第三方 `transmitText` |

其中“框架策略”和“业务策略”都属于 Strategy 应用；按课程分工，B 的业务证据还包括状态、模板方法、观察者和适配器。

## 6. 测试与真实结果

### B 的核心测试

`ScopeLifecycleTest` 覆盖：

- T02：singleton 两次获取为同一个对外对象；
- T03：prototype 两次获取为不同对象且不自动销毁；
- T08：初始化一次、按成功初始化完成顺序逆序销毁；
- 某个销毁失败后仍继续清理；
- 重复关闭不会重复销毁；
- 初始化失败不缓存，下一次可以重新创建。
- 缓存返回代理/对外引用，但销毁始终作用于原始目标；
- 代理创建失败后回滚已初始化目标且不遗留清理项。

### B 的业务测试

`LibraryServiceTest` 使用固定时钟 `2026-12-01`：

- T15：学生应还日期为 `2026-12-15`；
- T16：教师应还日期为 `2026-12-31`；
- T17：拒绝重复借阅时状态、记录、事件、短信均不增加；
- T18：只有当前借阅人可归还，成功归还恢复 AVAILABLE 并产生事件。

`LibraryIntegrationTest` 包含两条集成路径：第一条使用 `LibraryApplication.createContext()` 证明业务由 A 的真实容器完成构造器 DI，并经过 B 的 singleton/生命周期组件；第二条 `libraryBusinessUsesOfficialAopProxyAndMetricsDecorator` 显式装配 B 的真实 Scope/Lifecycle 与 C 的 `AopProxyFactory`、`MetricsBeanFactory`，验证图书服务对外是 JDK 代理、singleton 复用同一代理、递归 DI 不重复计数、借还方法不被误算成 Bean 获取，并保持状态、事件和短信行为正确。

### 执行命令

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export PATH="$JAVA_HOME/bin:$PATH"
mvn clean verify
```

本次真实结果：

```text
demo-library:       4 tests, 0 failures, 0 errors, 0 skipped
minispring-tests:  42 tests, 0 failures, 0 errors, 0 skipped
total:             46 tests, 0 failures, 0 errors, 0 skipped
BUILD SUCCESS
```

## 7. 运行图书演示

```bash
mvn -q -pl demo-library -am package
java -cp "demo-library/target/classes:minispring-core/target/classes" \
  edu.course.demo.library.LibraryApplication
```

演示使用内存仓储和模拟短信客户端，不访问数据库或真实短信网络。

## 8. 与 A/C 的交接

- A：无需修改 `DefaultBeanFactory`。默认装配点已经使用 B 的真实 Scope/Lifecycle，实现仍遵守 A 冻结的 SPI。
- C：`LibraryOperations` 的方法签名保持一致；命令包继续保持 `command → api` 单向依赖。
- C 的 AOP/Metrics 已合入 `b`。`DefaultLibraryService.borrow/returnBook` 的 `@Monitored` 方法已通过正式代理链和 Metrics 装饰器的联合测试。
- `SimpleScopeManager`、`SimpleLifecycleManager` 仍保留为 A 的早期引导代码，但默认 Context 已不再使用它们。

## 9. 当前限制

- 仅保证任务书要求的单线程正确性；内存仓储不提供并发事务。
- 日期使用 JVM 默认时区；单元测试使用固定 UTC 时钟避免日期漂移。
- 事件同步执行；监听器异常会反馈给调用方，未实现异步、重试或事件持久化。
- 短信为内存适配器，不进行真实网络请求。
