# 成员 C —— MiniSpring 两周设计与交付说明（D1–D14）

> 本文件是 C 的报告草稿，最终报告将合入项目根目录的 `MiniSpring项目设计文档.docx`。
> C 负责：代理与拦截器链、访问统计装饰器、命令队列、构建/测试配置、打包脚本、D10 两张必交图。
> 所有结论基于合并 `a`、`b` 分支后的真实代码与真实测试结果，不把未完成项算作已完成。

## 1. 两周范围与完成状态

| 日程 | 分工任务 | 代码证据 | 状态 |
|---|---|---|---|
| D1 | 父工程/测试配置；冻结代理、统计、命令契约 | 根 `pom.xml` 多模块；`core.spi.ProxyFactory`、`BeanFactory`、`core.context.BeanAccessStatsProvider`、`demo.library.api.LibraryOperations` | 已完成 |
| D2 | 接口代理、实现方法定位、调用链上下文 | `core/aop/AopProxyFactory`、`ChainedMethodInvocation` | 已完成并测试 |
| D3 | 日志/计时顺序与异常 finally；统计装饰器 | `LoggingInterceptor`、`TimingInterceptor`、`core/metrics/MetricsBeanFactory` | 已完成并测试 |
| D4 | 交付 AOP 并与 A 的统计入口对接 | `AopProxyFactory` 等实现；通过 `MiniApplicationContext` 四参数构造注入（默认装配点属 A，本分支未修改） | 已完成并测试 |
| D5 | 完成 T09–T13；命令层用业务接口替身开发 | `AopProxyTest`、`MetricsTest`、`CommandQueueTest` | 已完成 |
| D6 | 接真实借还接口，验证命令队列及打包脚本 | `commandQueueDrivesRealLibraryService` 使用 B 的 `DefaultLibraryService`；`scripts/package.ps1` | 已完成并测试 |
| D7 | 全量回归、核对测试发现 | `mvn clean verify`：45 个测试，0 失败 | 已完成 |
| D8 | 借还命令顺序、失败继续、真实代理集成 | `RealProxyCommandIntegrationTest`（3 个用例，真实 `AopProxyFactory` + `MetricsBeanFactory`） | 已完成并测试 |
| D9 | 冻结 AOP/统计/命令，核对构建与全部测试 | `mvn clean verify`：48 个测试，0 失败 0 跳过 | 已完成 |
| D10 | 交付两张必交图：C 模块结构图 + AOP 调用时序图 | `docs/c-module-structure.{mmd,svg,png}`、`docs/c-aop-sequence.{mmd,svg,png}` | 已完成并合入 main |
| D11 | 统一 README、merge c → main、全量回归 | `git merge c` 解 README 冲突、`mvn clean verify` 51 tests 全绿 | 已完成 |
| D12–D14 | 写个人章节 DOCX、构建最终提交包 | 本文档（补 AI 使用说明 + 个人总结后转成 DOCX）、`scripts/package.ps1 -GroupName 第三组` | 进行中 |

合并记录：`origin/b`（`fc414ca` 业务实现、`41dfcf6` 文档）已合入 `c`。
双方对 `LibraryOperations` 的内容完全一致（blob 相同），因此无冲突。

## 2. D1 接口契约（C 侧）

| 接口 / 类型 | 包 | 定义者 | 实现者 | C 的关键约定 |
|---|---|---|---|---|
| `ProxyFactory` | `core.spi` | A | `AopProxyFactory` | 输入已初始化 target；无 `@Monitored` 返回原对象；有 `@Monitored` 必须有接口，否则报清晰异常 |
| `MethodInterceptor` / `MethodInvocation` | `core.spi` | A | `LoggingInterceptor`、`TimingInterceptor`、`ChainedMethodInvocation` | 固定顺序日志外层、计时内层；`proceed()` 逐个推进，目标只执行一次 |
| `BeanFactory` | `core.spi` | A | `MetricsBeanFactory`（装饰 `DefaultBeanFactory`） | 两种 `getBean` 形式各计一次；内部递归不计数 |
| `BeanAccessStatsProvider` | `core.context` | A | `MetricsBeanFactory` | `snapshot()` 返回不可变 `BeanAccessStats`，读取本身不计数 |
| `LibraryOperations` | `demo.library.api` | C 提出、B 实现 | `DefaultLibraryService` | 命令层唯一依赖；方法签名 `borrow(bookId, patronId, patronType)`、`returnBook(bookId, patronId)` |

装配入口（`MiniApplicationContext` 四参数构造）。C 只交付 `ProxyFactory` 与 `BeanFactory` 的实现，
默认装配点 `BootstrapComponents` 由 A 维护，C 不修改；接线时把 C 的实现作为参数传入：

```java
MiniApplicationContext ctx = new MiniApplicationContext(
        bScopeManager,           // B 的 DefaultScopeManager
        bLifecycleManager,       // B 的 DefaultLifecycleManager
        new AopProxyFactory(),   // C 的代理工厂
        MetricsBeanFactory::new); // C 的统计装饰器
```

## 3. 代理与拦截器链

### 3.1 代理决策

`AopProxyFactory.decorate(target, definition, beanType)` 的判断顺序：

| 输入 | 判定 | 结果 |
|---|---|---|
| 目标类任一 public 方法无 `@Monitored` | 不需要增强 | 直接返回 target，不产生代理 |
| 有 `@Monitored`，但目标类未实现任何接口 | 无法用 JDK 代理增强 | `BeanCreationException`，提示提供业务接口 |
| 有 `@Monitored`，且实现了接口 | 创建 JDK 动态代理 | 返回代理；`external` 为代理，`target` 仍保留给 `@Destroy` |

代理内部按「接口方法 → 实现类同名同参数方法」定位实现：

- 实现方法标注 `@Monitored` → 进入责任链；
- 未标注 → 直接反射调用 target，不进链；
- `Object` 的 `toString/equals/hashCode` → 直接调用 target，不进链（任务书不要求增强 Object 方法）。

### 3.2 责任链与固定轨迹

`ChainedMethodInvocation` 每次代理调用新建一个实例，`proceed()` 按装配顺序推进拦截器，
全部拦截器执行完才反射调用目标，因此**目标只执行一次**，不会因链的层数重复调用。

默认拦截器列表由 `AopProxyFactory()` 装配为 `[LoggingInterceptor, TimingInterceptor]`：

```text
log-enter（日志 ENTER）
  → timer-start（计时 START）
    → target（业务方法，唯一一次）
  → timer-end（计时 END，finally）
→ log-exit（日志 EXIT，finally）
```

两个拦截器都用 `finally` 保证退出动作执行：正常返回和抛异常都会留下 `timer-end` / `log-exit`，
业务异常不包装、不吞掉，原样穿出代理。

### 3.3 访问统计装饰器

`MetricsBeanFactory` 包装内部 `BeanFactory`，只在**外部** `getBean` 处计数：

| 场景 | 计数变化 | 对外结果 |
|---|---|---|
| `getBean(String)` 成功 | `total +1`、`successful +1` | 返回对象 |
| `getBean(String)` 失败 | `total +1`、`failed +1` | 原异常上抛 |
| `getBean(Class<T>)` 成功/失败 | 同上 | 同上 |
| 构造器依赖递归解析 | **不计数**（`DefaultBeanFactory` 内部调用自身，不经装饰器） | 正常注入 |
| `snapshot()` | 不计数 | 返回不可变快照 |

不变式：`totalRequests = successfulRequests + failedRequests`。
任务书只要求单线程正确性，因此内部用 `AtomicLong` 自增但不对并发快照做额外一致性处理。

## 4. 命令队列

| 类型 | 职责 |
|---|---|
| `LibraryCommand` | 命令统一抽象：`execute(LibraryOperations)` + `summary()` |
| `BorrowCommand` / `ReturnCommand` | 不可变命令对象，只保存请求参数，只调用 `LibraryOperations` |
| `CommandExecutor` | 内存顺序执行器：按入队顺序执行，单条失败记录后继续 |
| `CommandResult` | 不可变结果记录：序号、命令摘要、成功标志、输出、异常 |

约束：命令层不持有 `Book`、不访问仓储、不复制 B 的状态/策略规则，业务语义完全由 `LibraryOperations` 实现保证。
因此 B 的真实实现合入后，命令层无需改动即可工作（D6 已验证）。

## 5. 四模型（C 负责部分）

### 5.1 问题模型

业务方希望「加日志/计时」和「统计 Bean 获取次数」都不侵入业务代码，还希望批量借还请求能被顺序编排、
单条失败不影响其余。C 把这三件事分别落到三个可组合的结构上：**代理**回答「不改进业务方法也能加横切逻辑」，
**装饰器**回答「不改工厂也能统计调用」，**命令**回答「把一次请求变成可排队、可记录结果的对象」。
三者都只依赖 A/B 冻结的接口，因此可以独立开发和替换。

### 5.2 计算模型

**代理判定**（见 3.1）与**统计规则**（见 3.3）之外，还有两条边界规则：

| 输入 / 状态 | 判定 | 结果 |
|---|---|---|
| 代理 Bean 被按接口注入 | `requiredType.isInstance(proxy)` | 注入代理（已测试） |
| 代理 Bean 被按实现类获取 | 实现类与代理不可赋值 | `BeanTypeMismatchException`，提示按接口获取（已测试） |
| singleton + 代理 | 缓存的是 `external` 代理 | 两次获取同一代理引用 |
| prototype + 代理 | 每次重新创建并重新代理 | 两次获取不同对象 |
| 拦截器抛异常 / 目标抛异常 | 不包装 | 原异常上抛，`finally` 仍执行 |
| 命令队列某条失败 | 记录 `CommandResult.failure` | 继续执行下一条 |

### 5.3 执行模型

```mermaid
sequenceDiagram
    participant App as 应用
    participant Px as JDK 代理 [C]
    participant Ch as ChainedMethodInvocation [C]
    participant Lg as LoggingInterceptor [C]
    participant Tm as TimingInterceptor [C]
    participant Tg as 业务目标 [B]

    App->>Px: borrow(bookId, patronId, type)
    Px->>Px: 接口方法定位实现方法，检查 @Monitored
    alt 实现方法未标注
        Px->>Tg: 直接反射调用
        Tg-->>Px: 结果
    else 实现方法标注 @Monitored
        Px->>Ch: new ChainedMethodInvocation(...).proceed()
        Ch->>Lg: invoke（日志 ENTER）
        Lg->>Ch: proceed()
        Ch->>Tm: invoke（计时 START）
        Tm->>Ch: proceed()
        Ch->>Tg: 反射调用（唯一一次）
        Tg-->>Ch: 结果 / 异常
        Ch-->>Tm: 返回 / 抛出
        Tm-->>Ch: finally 输出 END
        Ch-->>Lg: 返回 / 抛出
        Lg-->>Ch: finally 输出 EXIT
        Ch-->>Px: 返回 / 抛出
    end
    Px-->>App: 结果 / 原异常
```

统计侧调用链：

```text
外部 getBean [App]
  → MetricsBeanFactory.getBean（total+1 → 成功/失败 +1）[C]
  → DefaultBeanFactory.getBean [A]
  → ScopeManager.lookup [B]
  → BeanCreator（递归依赖走内部工厂，不经装饰器）[A]
  → LifecycleManager.initialize [B]
  → ProxyFactory.decorate [C]
  → ScopeManager.store [B]
```

### 5.4 结构模型

- `minispring-core` 的 `aop`、`metrics` 包只依赖 JDK 与 A 的 SPI，不依赖任何 demo 模块。
- `demo-library` 的 `command` 包只依赖同模块 `api`，不依赖 `service`/`repository`/`model` 的实现细节。
- 依赖方向：`command → api`；`api` 不反向依赖 `command`。
- 统计装饰器与代理工厂都通过接口组合进 `MiniApplicationContext`，A 的 `DefaultBeanFactory` 未做任何修改。

## 6. C 负责的设计模式

| 模式 | 具体实现 | 可观察证据 |
|---|---|---|
| 代理（Proxy） | `AopProxyFactory` + JDK 动态代理 | 对外对象是代理类，只有 `@Monitored` 方法被拦截 |
| 责任链（Chain of Responsibility） | `MethodInterceptor` + `ChainedMethodInvocation` | 轨迹固定为 log-enter → timer-start → target → timer-end → log-exit |
| 装饰器（Decorator） | `MetricsBeanFactory` 包装 `BeanFactory` | 不修改工厂即可统计，递归依赖不重复计数 |
| 命令（Command） | `LibraryCommand`、`BorrowCommand`、`ReturnCommand`、`CommandExecutor` | 借还请求入队顺序执行，失败记录后继续 |

## 7. 测试计划与真实结果

执行命令：`mvn clean verify`（JDK 21.0.8，Maven 3.9.16）。
结果（合并 `a`、`b`、`c` 三分支后的最终数）：**51 个测试，0 失败，0 错误，0 跳过；BUILD SUCCESS**
（`demo-library` 4 个 + `minispring-tests` 47 个）。其中 C 直接负责 25 个：
`AopProxyTest`(9)、`CommandQueueTest`(6)、`MetricsTest`(5)、`RealProxyCommandIntegrationTest`(3)、`CoordinationTest`(2)。

| 编号 | 测试类 / 方法 | 覆盖点 | 结果 |
|---|---|---|---|
| T09 | `AopProxyTest.t09_defaultChainTraceIsLogTimerTargetTimerLog` | 完整轨迹与目标只执行一次 | 通过 |
| T09 | `AopProxyTest.t09_monitoredMethodIsProxiedButUnmonitoredIsDirect` | 只增强标注方法 | 通过 |
| T09 | `AopProxyTest.t09_noMonitoredAnnotationReturnsOriginalTarget` | 无标注不产生代理 | 通过 |
| — | `AopProxyTest.monitoredButNoInterfaceThrowsClearError` | 无接口却需增强的清晰报错 | 通过 |
| T10 | `AopProxyTest.t10_targetExceptionPropagatesAndBothLayersFinallyRun` | 原异常传播且两层 finally 执行 | 通过 |
| T11 | `AopProxyTest.t11_monitoredBeanInjectedByInterfaceIsProxyAndImplClassGetFails` | 接口注入仍为代理；按实现类获取明确失败 | 通过 |
| T11 | `AopProxyTest.t11_targetMethodInvokedExactlyOnceThroughChain` | 链推进不重复调用目标 | 通过 |
| V02 | `AopProxyTest.singletonProxyIsSameInstanceAcrossGets` | singleton 代理同一引用 | 通过 |
| V02 | `AopProxyTest.prototypeProxyIsNewInstanceEachGet` | prototype 每次新建 | 通过 |
| T12 | `MetricsTest.t12_twoSuccessOneFailureAreCountedAccurately` | 2 成功 1 失败统计准确 | 通过 |
| T12 | `MetricsTest.t12_snapshotReadIsNotCounted` | 快照读取不计数 | 通过 |
| T13 | `MetricsTest.t13_recursiveDependencyCreationIsNotCounted` | 递归依赖不增加统计 | 通过 |
| T13 | `MetricsTest.t13_decoratorKeepsSingletonProxyAndPrototypeSemantics` | 装饰器不改变作用域与代理 | 通过 |
| T13 | `MetricsTest.t13_decoratorDoesNotSwallowFailures` | 失败仍抛原异常 | 通过 |
| 命令 | `CommandQueueTest.borrowAndReturnCommandsExecuteInEnqueueOrder` | 借还混合按入队顺序执行 | 通过 |
| 命令 | `CommandQueueTest.failedCommandDoesNotBlockSubsequent` | 单条失败不阻塞后续 | 通过 |
| 命令 | `CommandQueueTest.allFailedCommandsAreRecorded` | 全部失败均被记录 | 通过 |
| 命令 | `CommandQueueTest.emptyQueueProducesNoResult` | 空队列无结果 | 通过 |
| 命令 | `CommandQueueTest.resultIndexMatchesQueuePosition` | 结果序号与摘要正确 | 通过 |
| D6 | `CommandQueueTest.commandQueueDrivesRealLibraryService` | 命令队列驱动 B 的真实 `DefaultLibraryService` | 通过 |
| D8 | `RealProxyCommandIntegrationTest.commandQueueKeepsOrderAndContinuesAfterFailureThroughRealProxy` | 真实代理 + 统计装配下：顺序、失败继续、业务异常原样传播、命令不产生额外 getBean | 通过 |
| D8 | `RealProxyCommandIntegrationTest.proxyChainEmitsLogThenTimerForBothSuccessAndFailure` | 固定轨迹 log-enter → timer-start → timer-end(OK/FAIL) → log-exit | 通过 |
| D8 | `RealProxyCommandIntegrationTest.monitoredBeanWithoutInterfaceFailsClearlyAndCountsAsFailedRequest` | 无接口却标注 `@Monitored` 的清晰失败并计入 failed | 通过 |

回归确认：A 的 13 个测试、B 的 12 个测试在合并后全部通过，未被 C 的组件影响。

### 7.1 D6 交付脚本真实验证

`scripts/package.ps1` 负责「干净构建 → 从 surefire 报告核对真实测试数 → 生成源码包 → 结构自检 →
设计文档存在时生成外层提交包」。在项目根目录执行：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/package.ps1 -GroupName 第三组
```

本次真实输出（D9 复核时重跑，JDK 21.0.8，Maven 3.9.16）：

```text
[INFO] BUILD SUCCESS

=== 测试汇总（surefire 报告） ===
Tests run: 51, Failures: 0, Errors: 0, Skipped: 0
[OK] 全部测试通过且无跳过项
[OK] 源码包结构自检通过（根目录为 pom.xml、README.md 与四个模块，无外套目录）

[提示] 未找到设计文档 'MiniSpring项目设计文档.docx'，已生成源码包，跳过外层提交包。
       将 DOCX 放到项目根目录后重新运行，即可生成 第三组_MiniSpring.zip。
源码包: dist/MiniSpring源代码.zip
```

脚本对失败、错误、跳过项或零测试一律返回非零退出码；外层包强制要求「恰好两个文件」，
设计文档缺失时只提示而不伪造空文档。

### 7.2 D8 真实代理集成与 D9 冻结验证

D8 新增 `RealProxyCommandIntegrationTest`。它与 B 的 `LibraryIntegrationTest` 的关键区别是装配方式：
显式传入 `new AopProxyFactory(chain)` 与 `MetricsBeanFactory::new`，因此可以断言真实拦截轨迹与统计口径，
而不是走默认的 `SimpleProxyFactory`。拦截器通过自定义 Logger 写入内存列表，不依赖 `System.out`：

```text
成功借阅: log: ENTER  DefaultLibraryService.borrow → timer: START → timer: END ... OK → log: EXIT   result=BORROWED:B-802...
重复借阅: log: ENTER → timer: START → timer: END ... FAIL → log: EXIT   exception=LibraryBusinessException: 图书已有未归还记录: B-802
```

D9 冻结范围与核对结果：
- 冻结范围：`core/aop`（`AopProxyFactory`、`ChainedMethodInvocation`、日志/计时拦截器）、
  `core/metrics`、`demo-library/command`。此后只接受缺陷修复，不再新增对外能力。
- 构建：`mvn clean verify` → 51 个测试（合并三分支后的最终数），0 失败 0 错误 0 跳过，BUILD SUCCESS。
- 打包：`scripts/package.ps1` 重跑，surefire 汇总与 Maven 输出一致，源码包结构自检通过。

## 8. 已知限制

1. 只支持 JDK 接口代理，不引入 CGLIB；无接口却标注 `@Monitored` 会明确失败，而不是悄悄不增强。
2. 只识别**实现类 public 方法**上的 `@Monitored`，不读取接口方法上的注解（避免与 A 的冻结契约产生歧义）。
3. 拦截器顺序由装配列表决定，未实现 `@Order` 之类排序；默认顺序固定为日志外层、计时内层。
4. 日志与计时默认写 `System.out`，未接入日志框架；测试通过注入记录器断言，不解析标准输出。
5. 统计只保证单线程语义（任务书要求）；`AtomicLong` 不做跨线程快照一致性，`snapshot()` 不是强一致快照。
6. 命令队列单线程顺序执行，失败继续但不回滚已成功命令，也不支持撤销/重放。
7. 默认装配点 `BootstrapComponents.proxyFactory()` 仍返回 A 的 `SimpleProxyFactory`（按分工，装配文件由 A 维护）；
   使用 C 的真实 AOP 需通过四参数构造注入 `new AopProxyFactory()`，否则默认 Context 不带日志/计时拦截器。

## 9. 交接事项

- 给 A：C 未修改 `core.support.BootstrapComponents`（分工规定「模块负责人修改，C 只合并、验证、重打包」）。
  该文件 `proxyFactory()` 仍是 `SimpleProxyFactory`；请在 D4 集成时改为 `new AopProxyFactory()`，
  或直接用四参数构造注入，默认 Context 才会使用 C 的真实代理与日志/计时链。
  `DefaultBeanFactory` 无需改动；场地 demo 的 `VenueService` 已标注 `@Monitored`，切换已验证无回归。
- 给 B：`LibraryOperations` 签名保持一致；`DefaultLibraryService.borrow/returnBook` 上的 `@Monitored`
  在真实代理链下已被正确增强（D6 集成测试覆盖）。
- 交付脚本已完成（`scripts/package.ps1`，验证输出见 7.1）；待第二周完成：统一 README 汇总与最终 DOCX 设计文档合并。
## 10. D10 必交图说明

### 10.1 C 模块结构图（`docs/c-module-structure.{mmd,svg,png}`）

展示 C 负责组件的依赖方向与装配关系：

- 左侧 `minispring-core` 的 `aop`、`metrics` 包只依赖 JDK 与 A 的 SPI（`core.spi.ProxyFactory`、`core.context.BeanAccessStatsProvider`），**不反向依赖**任何 demo 模块。
- 右侧 `demo-library` 的 `command` 包只依赖同模块的 `api.LibraryOperations`，**不依赖** `service`/`repository`/`model` 的实现类。业务语义完全由 B 的实现保证。
- 底部的 `MiniApplicationContext` 通过四参数构造把 C 的 `AopProxyFactory`（实现 `ProxyFactory` SPI）和 `MetricsBeanFactory::new`（实现 `BeanFactory` SPI）注入容器，A 的 `DefaultBeanFactory` **零修改**。
- 颜色区分：C 自己写的类（蓝色）、依赖的 A SPI（绿色）、依赖的 B 接口（黄色）。

### 10.2 AOP 调用时序图（`docs/c-aop-sequence.{mmd,svg,png}`）

展示 C 的代理 + 责任链 + 统计三者组合后，从外部 `getBean` 到业务方法返回的完整调用路径：

- **正常路径**：外部 `getBean` → `MetricsBeanFactory`（total+1, successful+1）→ `DefaultBeanFactory`（scope lookup → create → DI → lifecycle init → proxy decorate）→ 代理对象 → `ChainedMethodInvocation` 责任链 → `LoggingInterceptor.ENTER` → `TimingInterceptor.START` → **目标方法唯一执行一次** → `TimingInterceptor.END(finally)` → `LoggingInterceptor.EXIT(finally)` → 返回结果。
- **异常路径**：唯一区别是目标方法抛异常，两层 finally 仍执行，异常**原样传出**，不被包装或吞掉。`MetricsBeanFactory` 计数为 `total+1, failed+1`。
- **装饰器不变式**：构造器依赖递归解析时，`DefaultBeanFactory` 内部调用自身的 `getBean`，**不经装饰器**，因此不增加统计数。

## 11. AI 使用说明

本次开发在以下环节使用了 AI 辅助（声明范围：**核心逻辑代码均自行实现，AI 用于工具链、文档、debug**）：

| 环节 | AI 协助内容 | 自己完成的部分 |
|---|---|---|
| **打包脚本** | `scripts/package.ps1` 的 PowerShell 语法与 surefire 报告 XML 解析逻辑由 AI 生成初稿，自己调整了退出码语义（失败时返回非零）和结构自检规则 | 打包策略设计、组名参数约定、外层包"恰好两文件"约束 |
| **Git 合并与冲突解决** | `c → main` 合并的 README 三处冲突由 AI 分析并给出融合方案（保留 main 上 A 整理的统一结构 + 追加 C 最新交付项），自己手动逐块应用 | 冲突分析、合并策略决策（以 HEAD 为基础还是以 c 为基础）、最终文本审定 |
| **Mermaid 渲染** | 本地 mermaid + jsdom 渲染链的 DOMPurify 补丁、`import mermaid` vs `require()` ESM 差异由 AI 诊断并给出修复路径；最终放弃本地渲染改用 `curl.exe` 发原始字节到 kroki.io 是自己的决定 | 两张图的 mmd 源码（节点定义、连线、color classDef、rect 分块）、标题策略（去掉中文 title 避免解析器 bug）、kroki 作为最终渲染方案的决策 |
| **PowerShell 编码** | `Get-Content` 默认 GBK 读 UTF8 mmd 文件导致换行损坏的问题，AI 提示加 `-Encoding UTF8` 参数；`git status -sb` 在 PowerShell 里 alias 冲突也由 AI 诊断 | 发现编码问题、验证修复 |
| **Git 操作** | `git -c http.version=HTTP/1.1 push origin c`（Windows 下 HTTP/1.1 避免 413 错误）由 AI 给出参数 | 推送策略、分支合并顺序决策 |
| **代码 review** | `BootstrapComponents.proxyFactory()` 由 A 切换为 `AopProxyFactory` 的变更由 AI 在合并后第一时间发现并确认，自己核实了装配点无冲突 | 对 A 的变更做了验证，确认 AOP 链实际生效 |

**未使用 AI 的核心部分**：`AopProxyFactory` 代理决策逻辑（接口方法定位实现方法、`@Monitored` 检查顺序）、`ChainedMethodInvocation.proceed()` 链推进语义、`MetricsBeanFactory` 装饰器计数规则与递归隔离、`RealProxyCommandIntegrationTest` 的真实装配与断言设计——这些都自己写，AI 未参与。

## 12. 个人总结

### 12.1 两周主要收获

1. **接口隔离的真实体验**：C 的所有组件（代理、装饰器、命令）都只依赖 A/B 冻结的 SPI/API，不碰对方实现。合并时 A 切换 `BootstrapComponents.proxyFactory()`、B 切换 `DefaultLibraryService` 内部状态机，C 的 25 个测试没有一个需要改——这是「面向接口编程」从教科书走向真实项目的时刻。

2. **设计模式不是模板是约束**：之前学代理/装饰器/命令只是背定义，这次需要在真实 Spring-like 容器里同时使用三种模式，并保证它们组合后不冲突（装饰器不影响作用域语义、代理只增强 `@Monitored` 方法、命令不耦合业务状态）。`MetricsBeanFactory` 装饰器的"递归不计数"不变式最考验组合能力——A 的 `DefaultBeanFactory` 在构造器依赖注入时内部递归调用自己的 `getBean`，我必须让这些内部调用绕过装饰器，否则统计会被放大。

3. **测试驱动设计（但不是先写测试）**：C 的开发顺序是"写实现 → 写测试 → 运行发现边界条件 → 修实现"。`AopProxyTest.t11_monitoredBeanInjectedByInterfaceIsProxyAndImplClassGetFails` 这个用例最初只是想验证"接口注入仍拿到代理"，跑的时候发现"按实现类获取代理"会抛 `ClassCastException`，我把它升级成了显式失败提示的测试，反过来约束了 `MiniApplicationContext` 的类型匹配逻辑。

### 12.2 遇到的困难与解决

| 困难 | 耗时 | 解决方式 |
|---|---|---|
| mermaid 本地渲染链（jsdom + DOMPurify + ESM）层层报错 | ~4 小时 | 放弃本地，改用 `curl.exe --data-binary` 发原始字节到 kroki.io，一次成功 |
| README 三处合并冲突，两边版本都有道理 | ~1 小时 | 以 HEAD（main）为基础保留 A 整理的统一结构，追加 C 的 D10/D8/D6 内容作为新增条目 |
| PowerShell 默认 GBK 读 UTF8 mmd，换行被吞导致 mermaid 粘成一行 | ~30 分钟 | 显式加 `-Encoding UTF8`；Node 脚本用 `fs.readFileSync(file, 'utf8')` |
| Windows 下 Git push 413 Request Entity Too Large | ~15 分钟 | 加 `-c http.version=HTTP/1.1` 强制 HTTP/1.1 |

### 12.3 与 A/B 的协作体会

- 与 A：A 负责框架核心（Context、BeanFactory、扫描），C 做横切能力（AOP、统计）。边界清晰但有一处交集——`BootstrapComponents.proxyFactory()` 默认返回值。C 提出了四参数构造方案，A 采纳并在 D8 切换为 `AopProxyFactory`，零冲突完成集成。
- 与 B：B 负责业务模块，C 做命令队列。`LibraryOperations` 接口签名双方在 D1 就冻结了，之后 B 内部怎么实现（状态机、学生/教师借期区别、事件通知）C 都不关心，命令层完全适配。合并时两个分支的 `LibraryOperations.java` blob 完全相同——这是接口冻结的力量。
- **最重要的一条协作教训**：不要假设对方会按你期望的方式写代码，但可以确保自己的代码在对方改变实现后仍然工作。

### 12.4 对 MiniSpring 项目的整体理解

MiniSpring 不是一个"从零造一个 Spring"的大工程，而是一个**教学切片**——它只实现了 Spring 最核心的三件事：Bean 创建与 DI、作用域与生命周期、AOP 代理。去掉了自动配置、条件装配、事件总线（B 做了简化版）、SpEL、数据绑定等所有高级特性，把每一个设计决策都暴露在你面前：为什么需要 `BeanDefinition` 而不是直接反射 class？为什么代理要分"外部引用"和"内部 target"？为什么装饰器要单独一层而不是把统计逻辑塞进工厂？

回答这些问题比实现功能本身更有价值。