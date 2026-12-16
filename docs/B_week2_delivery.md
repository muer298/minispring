# 成员 B —— 第二周（D8–D14）交付说明与全部代码讲解

本文是成员 B 的第二周报告草稿、代码讲解、演示手册和验收清单。内容对应当前 `b` 分支真实代码与真实执行结果，可直接提供给最终 DOCX 汇总。B 的职责是：**作用域、生命周期、受管对象表示，以及除 `command/` 外的完整图书借还业务**。

## 1. 交付结论

| 日程 | 要求 | 已完成证据 |
|---|---|---|
| D8 | 补齐借还、短信、事件和生命周期边界 | `LibraryBoundaryTest`、扩展后的 `ScopeLifecycleTest`、短信替换集成测试 |
| D9 | 冻结管理与图书业务；全量回归 | JDK 21 执行 `mvn clean verify`，56 个测试全部通过 |
| D10 | 框架核心结构图、借阅计算规则、业务章节 | 本文第 2、5、6 节；`b-core-structure.png/svg/mmd` |
| D11 | 同环境核查借还、通知、事件与清理 | 本文第 9 节与 `evidence/B_week2_verification.txt` |
| D12 | 演示作用域、销毁、借还、状态和短信替换 | `BWeek2Demo` 可运行入口 |
| D13 | 修复、回归和文档校正 | 短信适配器改为依赖接口；README 与测试数已更新 |
| D14 | 核对图书/生命周期证据及个人材料 | 本文第 10–13 节及最终清单 |

功能冻结点：第二周不再新增数据库、网络短信、并发、事务或 UI；只修复验收中发现的缺陷。

## 2. 框架核心结构图

![MiniSpring 框架核心结构与 B 模块职责](b-core-structure.png)

可编辑源文件：

- `docs/b-core-structure.mmd`：Mermaid 源码；
- `docs/b-core-structure.svg`：可缩放矢量图；
- `docs/b-core-structure.png`：报告和演示可直接引用的 PNG。

三人组件在一次 Bean 获取中的顺序是：

```text
外部 getBean
→ MetricsBeanFactory [C]
→ DefaultBeanFactory [A]
→ ScopeManager.lookup [B]
→ BeanCreator / 递归 DI [A]
→ LifecycleManager.initialize [B]
→ AopProxyFactory.decorate [C]
→ ScopeManager.store ManagedBean [B]
→ 返回 external
```

容器关闭时：

```text
MiniApplicationContext.close [A]
→ LifecycleManager.destroyAll [B]
→ ScopeManager.clear [B]
```

## 3. B 的框架代码逐类讲解

### 3.1 `ScopeManager`：作用域契约

位置：`minispring-core/.../spi/ScopeManager.java`。

```java
Optional<ManagedBean> lookup(String name);
boolean isSingleton(ScopeType scope);
void store(String name, ManagedBean bean);
void clear();
```

- `lookup`：A 创建对象前查询 singleton 缓存；
- `isSingleton`：统一判断作用域；
- `store`：只有完整创建成功后由 A 调用；prototype 必须是 no-op；
- `clear`：容器关闭后释放缓存引用。

接口不负责反射创建、DI 或代理，确保 B 不复制 A/C 的逻辑。

### 3.2 `ManagedBean`：目标对象与对外对象分离

位置：`minispring-core/.../spi/ManagedBean.java`。

```java
public record ManagedBean(
        String name,
        Object target,
        Object external,
        ScopeType scope) {
}
```

- `target`：A 创建并由 B 初始化的原始对象，`@Destroy` 必须作用于它；
- `external`：C 增强后的最终对象；没有增强时等于 target，有增强时通常是 JDK 代理；
- `scope`：决定是否缓存；
- `name`：缓存键及生命周期跟踪键。

这是 A/B/C 组合的关键数据结构：singleton 缓存的是 `external`，但生命周期销毁的是 `target`。

### 3.3 `DefaultScopeManager`：singleton/prototype 策略

位置：`minispring-core/.../scope/DefaultScopeManager.java`。

核心存储：

```java
private final Map<String, ManagedBean> singletons = new LinkedHashMap<>();
```

查询直接按名称返回：

```java
return Optional.ofNullable(singletons.get(name));
```

保存时先检查缓存键与 Bean 名称一致，再判断作用域：

```java
if (!isSingleton(bean.scope())) {
    return;
}
singletons.putIfAbsent(name, bean);
```

因此：

- singleton 第一次创建后进入缓存，后续获得同一个 `external`；
- prototype 每次重新创建、初始化和代理，不进入缓存；
- 已存在 singleton 不允许被静默覆盖；
- 项目只要求单线程语义，不引入并发容器和锁。

注意：这里的 singleton/prototype 是**容器作用域**，不是 GoF Singleton/Prototype 模式。

### 3.4 `LifecycleManager`：生命周期契约

位置：`minispring-core/.../spi/LifecycleManager.java`。

```java
void initialize(Object target, BeanDefinition definition);
void onCreationFailed(Object target, BeanDefinition definition);
void destroyAll();
```

- `initialize`：依赖注入完成后、代理之前执行；
- `onCreationFailed`：初始化成功但代理失败时回滚；
- `destroyAll`：关闭时逆序销毁成功初始化的 singleton。

### 3.5 `DefaultLifecycleManager.initialize`：初始化和跟踪

位置：`minispring-core/.../lifecycle/DefaultLifecycleManager.java`。

主要顺序：

```java
Method init = findSingleCallback(type, Init.class, definition);
Method destroy = findSingleCallback(type, Destroy.class, definition);
invoke(init, target, definition, "@Init");
if (definition.scope() == ScopeType.SINGLETON) {
    initializedSingletons.put(name, entry);
}
```

重要规则：

1. 先验证 `@Init` 和 `@Destroy` 的签名；
2. 每种回调最多一个；
3. 回调必须 `public`、非 static、无参数、返回 void；
4. `@Init` 成功后才跟踪 singleton；
5. prototype 会初始化，但不加入自动销毁序列。

第二周新增测试验证了非 public、错误返回类型和多个 `@Init` 均明确失败。

### 3.6 `onCreationFailed`：代理失败回滚

可能出现：

```text
构造成功 → @Init 成功 → C 创建代理失败
```

此时对象已可能打开资源，却没有成功对外交付。B 根据名称和对象身份移除跟踪项，并对已经初始化的 target 执行回滚 `@Destroy`：

```java
LifecycleEntry entry = initializedSingletons.get(name);
if (entry != null && entry.target() == target) {
    initializedSingletons.remove(name);
    invoke(entry.destroyMethod(), target, definition, "创建回滚 @Destroy");
}
```

这保证失败对象不进入缓存，也不会在容器关闭时被重复销毁。

### 3.7 `destroyAll`：逆序清理和异常继续

依赖对象先初始化，上层对象后初始化；销毁必须反过来：

```text
初始化：Repository → Operation → Service
销毁：  Service → Operation → Repository
```

实现先复制并清空跟踪表，再从末尾向前清理：

```java
List<LifecycleEntry> entries = new ArrayList<>(initializedSingletons.values());
initializedSingletons.clear();
for (int i = entries.size() - 1; i >= 0; i--) {
    // 调用 @Destroy；异常先收集，继续清理其他对象
}
```

先清空使重复 `close()` 不重复销毁；异常收集使一个 Bean 清理失败不会阻止其他 Bean，额外异常以 suppressed exception 保存。

## 4. B 的图书业务代码逐类讲解

### 4.1 API

| 类 | 作用 |
|---|---|
| `LibraryOperations` | B 维护的公开借还接口；C 的命令队列只依赖它 |
| `LibraryBusinessException` | 表示可预期的业务规则拒绝，与系统编程错误区分 |

```java
String borrow(String bookId, String patronId, String patronType);
String returnBook(String bookId, String patronId);
```

命令层不接触 Book、仓储和规则，所以不会复制 B 的业务逻辑。

### 4.2 领域模型

| 类 | 作用 |
|---|---|
| `Book` | 图书聚合，保存编号、书名、状态对象和当前借阅人 |
| `BookStatus` | `AVAILABLE` / `BORROWED` 可观察状态 |
| `PatronType` | `STUDENT` / `TEACHER`，负责安全解析字符串 |
| `LoanRecord` | 保存图书、借阅人、类型、借阅日、应还日和归还日 |

`Book` 不暴露任意设置状态的方法给业务服务，而是委托当前状态对象：

```java
public void borrowBy(String patronId) {
    state.borrow(this, patronId);
}

public void returnBy(String patronId) {
    state.returnBook(this, patronId);
}
```

`LoanRecord.active()` 以 `returnedOn == null` 判断有效借阅，归还只补充归还日期，不覆盖原借期证据。

### 4.3 状态模式

| 类 | 行为 |
|---|---|
| `BookState` | 统一 `status/borrow/returnBook` 契约 |
| `AvailableState` | 允许借阅并迁移到 Borrowed；拒绝归还 |
| `BorrowedState` | 拒绝重复借阅；只允许当前借阅人归还 |

状态转移：

```text
AVAILABLE --合法借阅--> BORROWED
BORROWED  --当前借阅人归还--> AVAILABLE
```

非法操作抛 `LibraryBusinessException`，不会产生成功事件。

### 4.4 仓储

| 类 | 作用 |
|---|---|
| `InMemoryBookRepository` | 按编号保存图书；拒绝重复编号；缺失图书明确报错 |
| `InMemoryLoanRepository` | 保存历史记录、检查未归还记录、按图书和借阅人查找有效记录 |

仓储使用内存集合，不实现数据库、事务和并发，这与任务范围一致。

### 4.5 策略模式

| 类 | 作用 |
|---|---|
| `LoanPolicy` | 返回借阅人类型和借期天数 |
| `StudentLoanPolicy` | 学生 14 天 |
| `TeacherLoanPolicy` | 教师 30 天 |
| `LoanPolicyResolver` | 按 `PatronType` 查找策略 |

增加新的借阅人类型时，可以新增策略而不把大量 `if/else` 写进服务。

### 4.6 模板方法

`LibraryOperationTemplate<R>` 固定共同流程：

```java
public final R execute(String bookId, String patronId, String patronType) {
    validateInput();
    Book book = books.require(bookId);
    LocalDate today = LocalDate.now(clock);
    R result = apply(book, patronId, patronType, today); // 子类扩展点
    publisher.publish(successEvent(...));              // 成功后统一发事件
    return result;
}
```

子类：

- `BorrowOperation`：选择借期策略、检查未归还记录、状态迁移、保存 LoanRecord；
- `ReturnOperation`：查找有效记录、校验归还人、恢复状态、填写归还日期。

模板的价值是借阅和归还共享“校验 → 加载 → 执行业务 → 发布成功事件”的骨架，但保留真实扩展点。

### 4.7 `DefaultLibraryService`：业务门面

服务实现 `LibraryOperations`，只协调两个操作对象并生成回执：

```java
@Monitored
public String borrow(...) {
    LoanRecord record = borrowOperation.execute(...);
    return "BORROWED:" + ...;
}
```

借还方法标注 `@Monitored`，因此 C 的正式 AOP 会生成接口代理并执行日志/计时链。服务本身不关心代理实现。

### 4.8 观察者模式

| 类 | 作用 |
|---|---|
| `LibraryEvent` | 不可变成功事件：类型、图书、借阅人、日期、说明 |
| `LibraryEventListener` | 观察者接口 |
| `AuditEventListener` | 保存审计事件 |
| `NotificationEventListener` | 把事件转成通知 |
| `SynchronousEventPublisher` | 按顺序同步通知两个监听器 |

只有操作成功后模板才发布事件，所以业务规则拒绝不会产生“成功审计”或短信。

### 4.9 适配器和可替换短信

| 类 | 作用 |
|---|---|
| `NotificationSender` | 项目统一通知接口 `send` |
| `ThirdPartySmsClient` | 假想供应商接口 `transmitText` |
| `SmsNotificationAdapter` | 把 `send` 转为 `transmitText` |
| `RecordingSmsClient` | 默认内存短信实现，用于测试和计数 |
| `ConsoleSmsClient` | 第二种实现，用于 D12 替换演示 |

第二周把适配器构造器从具体类改为接口：

```java
public SmsNotificationAdapter(ThirdPartySmsClient client) {
    this.client = client;
}
```

`LibraryApplication.createContext(smsClientType)` 只替换注册的供应商类，`DefaultLibraryService`、事件发布器和通知监听器均不修改，体现依赖倒置和适配器的真实可替换性。

### 4.10 装配与演示

| 类 | 作用 |
|---|---|
| `LibraryApplication` | 真实容器装配和简洁借还入口；支持选择短信实现 |
| `BWeek2Demo` | D12 综合演示：作用域、生命周期、借还、状态、失败路径和短信替换 |

## 5. 借阅计算模型

设：

- `d0`：借阅日期；
- `t`：借阅人类型；
- `L(t)`：借期天数；
- `dDue`：应还日期。

借期策略：

```text
L(STUDENT) = 14
L(TEACHER) = 30
dDue = d0 + L(t)
```

借阅成功条件：

```text
bookExists
∧ status = AVAILABLE
∧ patronType ∈ {STUDENT, TEACHER}
∧ noActiveLoan(bookId)
```

归还成功条件：

```text
bookExists
∧ status = BORROWED
∧ patronId = currentBorrower
∧ activeLoan(bookId, patronId) exists
```

失败无副作用不变式：

```text
规则拒绝 ⇒ 状态不变 ∧ 记录不增 ∧ 成功事件不增 ∧ 短信不增
```

## 6. 图书业务执行模型

### 6.1 借阅

```text
LibraryOperations.borrow
→ 校验 bookId / patronId
→ 加载 Book
→ 解析 PatronType
→ LoanPolicyResolver 选择 14/30 天
→ 检查无有效借阅记录
→ BookState.borrow 状态迁移
→ 保存 LoanRecord
→ 发布 BORROWED 事件
→ AuditEventListener + NotificationEventListener
→ SmsNotificationAdapter
→ 返回含应还日期的回执
```

### 6.2 归还

```text
LibraryOperations.returnBook
→ 校验输入并加载 Book
→ 查找当前借阅人的有效记录
→ BorrowedState 校验借阅人并恢复 AVAILABLE
→ LoanRecord.markReturned
→ 发布 RETURNED 事件
→ 审计 + 短信
→ 返回归还回执
```

## 7. B 负责的模式证据

| 模式/思想 | 代码 | 可观察证据 |
|---|---|---|
| 框架策略 | `ScopeManager` / `DefaultScopeManager` | singleton 同一引用，prototype 每次新建 |
| 业务策略 | `LoanPolicy` 两个实现 | 学生 14 天，教师 30 天 |
| 状态 | `BookState` 两个实现 | AVAILABLE ↔ BORROWED；非法转移拒绝 |
| 模板方法 | `LibraryOperationTemplate` | 固定骨架，借阅/归还覆盖扩展点 |
| 观察者 | Publisher + 两个 Listener | 成功操作同步产生审计与通知 |
| 适配器 | `SmsNotificationAdapter` | 统一通知接口适配两个短信供应商 |

## 8. D8 边界测试矩阵

| 测试类 | 覆盖内容 |
|---|---|
| `ScopeLifecycleTest` | singleton、prototype、Init、逆序 Destroy、销毁异常继续、重复关闭、初始化失败重试、代理失败回滚、target/external 分离、非法生命周期签名 |
| `LibraryServiceTest` | 学生/教师借期、重复借阅失败无副作用、归还状态和事件 |
| `LibraryBoundaryTest` | 缺失图书、非法类型、空参数、错误归还人，全部验证无额外副作用 |
| `LibraryIntegrationTest` | 真实容器、正式 AOP/Metrics、singleton 代理、短信供应商替换 |
| `CommandQueueTest` | C 的命令通过 `LibraryOperations` 驱动 B 的真实业务 |

## 9. D11–D12 复现与真实结果

### 9.1 环境

```text
JDK 21
Maven 3.9+
macOS / Linux 使用 ':' 作为 classpath 分隔符
Windows 使用 ';'
```

### 9.2 全量测试

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export PATH="$JAVA_HOME/bin:$PATH"
mvn clean verify
```

真实结果：

```text
demo-library:       8 tests, 0 failures, 0 errors, 0 skipped
minispring-tests:  48 tests, 0 failures, 0 errors, 0 skipped
total:             56 tests, 0 failures, 0 errors, 0 skipped
BUILD SUCCESS
```

### 9.3 B 综合演示

```bash
mvn -q -pl demo-library -am package
java "-Dfile.encoding=UTF-8" \
  -cp "demo-library/target/classes:minispring-core/target/classes" \
  edu.course.demo.library.BWeek2Demo
```

演示会依次证明：

1. singleton 同一、prototype 不同；
2. singleton 逆序销毁、prototype 初始化两次但自动销毁零次；
3. 学生 14 天、教师 30 天；
4. 重复借阅明确拒绝；
5. BORROWED → AVAILABLE；
6. 审计与短信数量正确；
7. 替换为 ConsoleSmsClient 后业务代码不变。

完整输出保存在 `docs/evidence/B_week2_verification.txt`。

## 10. 设计决策记录

### 决策 1：缓存 `ManagedBean`，而不是只缓存原始对象

原因：singleton 对外必须重复返回同一个代理，同时 `@Destroy` 又必须作用于原始 target。代价是每个缓存项保存两个引用，但换来了代理和生命周期语义的正确组合。

### 决策 2：生命周期只自动销毁 singleton

原因：容器跟踪 singleton 的完整寿命；prototype 交付调用方后使用期限由调用方决定。自动保存所有 prototype 会造成内存占用并可能过早或重复销毁。

### 决策 3：只有完整创建成功后才缓存

顺序固定为“创建 → Init → 代理 → 缓存”。初始化或代理失败均不能留下半成品。已初始化目标在代理失败时通过 `onCreationFailed` 回滚销毁。

### 决策 4：业务拒绝发生在成功事件之前

所有可预期校验在状态、记录和事件发布之前完成；因此失败不会产生审计或短信。仓储与状态双重保护有效借阅约束。

### 决策 5：短信适配器依赖供应商接口

适配器依赖 `ThirdPartySmsClient`，而非 `RecordingSmsClient` 具体类。这样替换供应商只改容器注册，不改服务、模板、事件或通知监听器。

## 11. B 的个人贡献

| 类别 | 个人成果 |
|---|---|
| 框架核心 | ScopeManager、DefaultScopeManager、ManagedBean 使用、LifecycleManager、DefaultLifecycleManager |
| 生命周期边界 | Init/Destroy 合法性、失败恢复、代理失败回滚、逆序清理、异常继续、重复关闭、prototype 不销毁 |
| 图书业务 | 领域模型、状态、仓储、借期策略、模板操作、业务门面 |
| 事件通知 | 同步事件、审计、通知、短信适配和供应商替换 |
| 容器集成 | 图书业务接入 A 的容器和 C 的正式代理/Metrics |
| 测试 | T02、T03、T08、T15–T18及第二周边界/替换测试 |
| 文档演示 | 核心结构图、借阅计算规则、完整代码讲解、BWeek2Demo、真实结果证据 |

建议个人贡献率按团队计划填写 33.3%，不按代码行数夸大贡献。

## 12. 个人总结

本项目让我理解了“创建对象”和“管理对象”是两件不同的事。A 的 BeanFactory 负责找到定义并构造目标，B 的作用域与生命周期则决定对象是否复用、何时初始化、失败后如何恢复、关闭时如何安全清理。`ManagedBean(target, external)` 是最关键的协作点：它使 B 的缓存和销毁语义能与 C 的 JDK 代理同时成立。

图书业务部分不只是完成借还功能，而是把可变化规则拆成策略，把状态合法性放进状态对象，把公共执行骨架放进模板方法，再通过观察者和适配器隔离审计、通知与第三方短信。第二周的短信替换演示进一步验证了这些模式不是“为了写模式而写模式”，而是真正降低修改影响范围。

调试过程中最重要的经验是：不能只验证成功路径。初始化失败、代理失败、销毁失败、重复关闭、错误借阅人和非法借阅类型都必须有可复现测试；同时文档里的测试数量、命令和限制必须与真实运行结果一致。

## 13. D14 最终验收清单

- [x] B 所属代码和提交记录可追溯；
- [x] Scope/Lifecycle 核心测试通过；
- [x] 图书业务及失败无副作用测试通过；
- [x] B 图书业务与 C 正式 AOP/Metrics 集成通过；
- [x] 命令队列调用 B 真实接口通过；
- [x] 框架核心结构图完成；
- [x] 借阅计算规则和业务章节完成；
- [x] 作用域/销毁/借还/状态/短信替换演示完成；
- [x] 至少两条设计决策完成；
- [x] 个人贡献和总结完成；
- [x] JDK 21 全量 `mvn clean verify` 通过；
- [ ] 最终 DOCX 由 C 汇总后，B 需再核对本章节排版和图号；
- [ ] 最终外层压缩包生成后，B 需从压缩包重新解压执行一次 B 演示。

## 14. 已知限制

1. 容器和内存仓储只保证任务要求的单线程语义；
2. prototype 由调用方负责销毁；
3. 事件同步执行，未提供异步、重试或持久化；
4. 短信实现均为本地替身，不发送真实网络消息；
5. 日期使用 JVM 默认时区，单元测试用固定 Clock 保证确定性；
6. 没有数据库、事务、前端和权限系统，这些均不在任务范围内。
