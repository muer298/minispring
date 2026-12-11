# 成员 A —— 第二周（D8–D14）集成、冻结与交付说明

> 本文件是 A 第二周的报告草稿与证据清单，供 C 汇总最终 DOCX 使用。
> A 负责的最终章节：Bean 创建及注入时序图、Bean 获取计算规则、场地章节、框架层设计决策与个人总结。
> 所有数字与命令输出均来自 `a` 分支的真实执行，不伪造。

## 1. 分支与集成状态

`a` 分支已按团队约定在同一条主线上集成三人的第一周成果，合并顺序与提交：

```
2933eb1 merge(c): 集成成员C第一周代理/统计/命令队列
41dfcf6 docs(b): document first-week implementation and tests
fc414ca feat(b): complete first-week scope lifecycle and library
9ea9856 docs: 在 README 写明成员A第一周成果与D4-D7交接
ba044ec feat(a): 完成成员A第一周容器核心、场地登记与扫描
```

三个分支均从 A 第一周提交 `9ea9856` 分叉，`b`、`c` 为兄弟关系；合并无冲突。
原因是 D1 冻结的 SPI 契约被三方共同遵守，`LibraryOperations` 在 b/c 中字节级一致。

## 2. D8：真实代理集成与扫描一致性

### 2.1 默认装配切换到真实实现

D8 之前，`BootstrapComponents.proxyFactory()` 返回 A 早期引导用的 `SimpleProxyFactory`；
D8 之后改为 C 的真实 `AopProxyFactory`，并提供统计装饰器入口。A 的容器代码零改动：

```java
// core.support.BootstrapComponents（A 维护的装配点）
public static ProxyFactory proxyFactory() { return new AopProxyFactory(); }
public static Function<BeanFactory, BeanFactory> metricsDecorator() {
    return MetricsBeanFactory::new;
}
```

因此无参 `new MiniApplicationContext()` 首次完整运行 A 的创建/扫描 + B 的 Scope/Lifecycle + C 的 AOP；
需要统计时用四参构造传入 `metricsDecorator()`。`SimpleProxyFactory` 保留为历史引导代码，
仅供显式需要自定义拦截器的场景使用，默认不再装配。

### 2.2 扫描与显式注册一致性（A 的新增测试）

`ScanConsistencyTest`（2 个测试）用同一个 `ScannedAuditService` 类，分别通过
「显式 register」和「scan 组件包」两种来源装配，对比可观察行为：

| 观测点 | 扫描来源 | 显式注册来源 | 一致 |
|---|---|---|---|
| 注册/扫描阶段 @Init 次数 | 0 | 0 | 是 |
| 启动后 @Init 次数 | 1 | 1 | 是 |
| 构造器 DI 注入 `AuditLog` 生效 | 是 | 是 | 是 |
| `@Monitored` 方法产生 JDK 代理 | 是 | 是 | 是 |
| singleton 两次获取为同一对外对象 | 是 | 是 | 是 |
| 关闭时 @Destroy 次数 | 1 | 1 | 是 |
| 扫描 + 显式同名 / 显式 + 扫描同名 | `DuplicateBeanDefinitionException` | 同左 | 是 |

这验证了 D8 的要求：扫描只是新增一种定义来源，不改变创建、初始化、代理、作用域和关闭语义。

### 2.3 无接口被 @Monitored 的负向验证

演示过程中实际触发了一次 C 的负向规则：`BookingService` 标注 `@Monitored` 但未实现接口时，
真实 AOP 工厂抛出 `BeanCreationException: @Monitored 只能增强实现了接口的类`。
为演示添加 `BookingOperations` 接口后扫描路径恢复正常。该现象说明真实 AOP 已在扫描链路上生效，
而不是被 A 的过渡实现绕过。

## 3. D9：冻结范围与全量回归

冻结后不再改动的 A 侧公开面：

- `MiniApplicationContext` 的 `register / scan / start / getBean / close` 行为与状态机；
- `BeanFactory / ScopeManager / LifecycleManager / ProxyFactory / MethodInterceptor / MethodInvocation / BeanAccessStatsProvider` 七个 SPI 签名；
- `BeanDefinition` 记录结构与 `DefaultBeanDefinitionRegistry` 的重名拒绝语义；
- 注解 `@Component / @Qualifier / @Init / @Destroy / @Monitored`；
- 场地登记业务 API（`VenueOperations`）与回执/通知规则。

全量回归命令与真实结果：

```bash
mvn clean verify
# minispring-tests: Tests run: 42, Failures: 0, Errors: 0, Skipped: 0
# demo-library:     Tests run:  4, Failures: 0, Errors: 0, Skipped: 0
# 合计 46 个测试，BUILD SUCCESS
```

真实截图证据（时间戳 2026-12-11 15:02）：

![全量回归结果：tests 42 通过、五个模块 SUCCESS、BUILD SUCCESS](screenshots/01-mvn-clean-verify.png)

![demo-library 测试结果：LibraryServiceTest，Tests run 4，全部通过](screenshots/02-demo-library-tests.png)

> 两张合计证明 42 + 4 = 46 个测试全部通过；第一张只显示 `minispring-tests` 的 42 项，
> 第二张补齐 `demo-library` 的 4 项（B 的图书业务测试，由 B 负责，此处仅作全量回归的完整性证据）。

## 4. D10：Bean 创建及注入时序图（最终版）

三人组件已合入，时序图更新为真实实现（相对第一周草稿，把 C 的代理标记为真实 AOP、
把统计装饰器标记为默认可选装配）。同目录下 `bean-creation-sequence.png` 是本图的 PNG 渲染版，
可直接插入 DOCX：

```mermaid
sequenceDiagram
    participant App as 应用
    participant Ctx as MiniApplicationContext [A]
    participant Met as MetricsBeanFactory [C,可选]
    participant BF as DefaultBeanFactory [A]
    participant Sc as DefaultScopeManager [B]
    participant Cr as BeanCreator [A]
    participant Lf as DefaultLifecycleManager [B]
    participant Px as AopProxyFactory [C]

    App->>Ctx: register / scan → 仅保存 BeanDefinition
    App->>Ctx: start() → RUNNING
    App->>Ctx: getBean(VenueOperations.class)
    opt 装配了统计装饰器
        Ctx->>Met: 外部请求，计一次
        Met->>BF: getBean(type)
    end
    BF->>Sc: lookup(name)
    alt 命中 singleton 缓存
        Sc-->>BF: ManagedBean.external（可能是代理）
    else 未缓存
        BF->>Cr: create(def, 内部 BF, 创建栈)
        Cr->>BF: 递归解析构造器依赖（内部工厂，不经装饰器、不重复统计）
        BF->>Sc: 依赖也走 lookup/创建
        Cr-->>BF: target
        BF->>Lf: initialize(target, def) → @Init
        BF->>Px: decorate(target, def) → 原对象或 JDK 接口代理
        Px-->>BF: external
        BF->>Sc: store(name, ManagedBean(target, external, scope))
    end
    BF-->>Ctx: external
    Ctx-->>App: external
    Note over BF,Cr: 失败：不 store、onCreationFailed 回滚、创建栈弹栈、异常原样上抛
    App->>Ctx: close()
    Ctx->>Lf: destroyAll() 逆序、单项失败继续
    Ctx->>Sc: clear()
```

扫描走同一条流水线：`ComponentScanner` 只产出 `BeanDefinition` 并写入同一注册表，
后续创建、初始化、代理、缓存、销毁与显式注册完全相同（见第 2.2 节证据）。

## 5. D10：Bean 获取计算规则（最终版）

| 输入 / 当前状态 | 判定与状态变化 | 结果 |
|---|---|---|
| `register/scan` 时状态 ≠ NEW | 拒绝 | `IllegalStateException` |
| 定义名称已存在（含扫描与显式互相重名） | 不得覆盖 | `DuplicateBeanDefinitionException` |
| `getBean(String)` 名称未注册 | 精确匹配失败 | `NoSuchBeanException` |
| `getBean(Class<T>)` 候选 = 0 / >1 | 按 `type.isAssignableFrom(beanClass)` 统计 | 缺失 / `AmbiguousBeanException` |
| 命中 singleton 缓存 | 直接返回缓存的 `external` | 同一对外引用，不再创建 |
| 创建栈已含该名称 | 按入栈顺序还原路径并追加当前名称 | `CircularDependencyException("A -> B -> A")` |
| public 构造器数量 ≠ 1 | 拒绝猜测 | `BeanCreationException` |
| 参数有 `@Qualifier` | 按名称取，再校验可赋值 | 名称缺失 / 类型不符明确失败 |
| 参数无 `@Qualifier` | 内部工厂按类型解析 | 不注入 null，不支持值类型 |
| 标注 `@Monitored` 却无业务接口 | C 的真实 AOP 工厂拒绝 | `BeanCreationException` |
| 创建/初始化/代理任一步失败 | 不写缓存、回滚跟踪、弹栈 | 原异常上抛，下次可重试 |
| `close()` | 仅首次生效，逆序销毁、失败继续 | 重复调用无副作用 |

统计不变式（C）：`totalRequests = successfulRequests + failedRequests`；外部 `getBean` 每次计一次，
内部递归依赖不计数，读取 `getBeanAccessStats()` 快照本身不计数。

## 6. D11–D14：场地章节与演示证据

### 6.1 场地业务计算规则

`VenueService.reserve(activityId, room, leader)` 的顺序：
保存 `"活动编号:场地名称"` 到 `VenueStore` → 生成回执 `"场地已登记:活动编号:场地名称"` →
经 `@Qualifier("emailNotice")` 选中的 `NoticeSender` 向负责人发送回执 → 返回回执。
`getRegisteredCount()` 返回登记条数。`@Monitored` 的 `reserve` 在真实容器里被 AOP 代理，
调用时经过日志外层、计时内层的责任链。

场地登记独立运行的真实截图（回执、登记总数、模拟通知三行齐全）：

![VenueApplication 运行截图：AOP 日志/计时链、回执、登记总数 1、通知小林](screenshots/05-venue-application.png)

### 6.2 演示命令（真实可复现）

```bash
cd D:/大学作业/大三上/软件开发框架与设计模式/MiniSpring/minispring
mvn clean verify

# 场地登记（真实 AOP）
java "-Dfile.encoding=UTF-8" -cp "demo-venue/target/classes;minispring-core/target/classes" edu.course.demo.venue.VenueApplication

# A 的框架综合演示：注册/DI/循环/扫描/场地
java "-Dfile.encoding=UTF-8" -cp "demo-venue/target/classes;minispring-core/target/classes" edu.course.demo.venue.FrameworkDemo
```

> 注：`-Dfile.encoding=UTF-8` 必须带引号。PowerShell 会把不带引号的该参数拆开，
> 报"找不到或无法加载主类 .encoding=UTF-8"；带引号在 bash/PowerShell 下都可用。

### 6.3 综合演示真实输出（摘要）

```text
== 1. 注册 / 按名称与接口查找 ==
按名称: VenueStore，两次获取同一实例=true
== 2. 构造器 DI + Qualifier ==
[AOP-LOG] ENTER  VenueService.reserve ...
Qualifier 选中 emailNotice: 场地已登记:DEMO-1:实验楼 302
== 3. 循环依赖完整路径 ==
检测到循环: 检测到构造器循环依赖: a -> b -> a
失败标记已复位，其他 Bean 仍可取: true
== 4. 限定目录扫描（DI / @Init / 真实代理一致）==
扫描阶段已初始化数量: 0（应为 0）
扫描后 @Init 次数: 1
扫描后是 JDK 代理: true
调用增强方法: 已预约:扫描演示
构造器 DI 生效，记录数: 1
== 5. 场地登记 + 真实 AOP + 访问统计 ==
场地已登记:A-801:教学楼 201
访问统计: total=1, success=1, failed=0（读取快照不计入）
```

综合演示的真实截图（图 1 展示第 ①–⑤ 段，其第 ⑤ 段末尾被终端截断；图 2 补齐第 ⑤ 段的回执与统计）：

![FrameworkDemo 截图上半：查找/DI+Qualifier/循环 a->b->a+标记复位/扫描一致性/场地 AOP 开头](screenshots/03-framework-demo-part1.png)

![FrameworkDemo 截图下半：第 5 段场地登记回执与访问统计 total=1/success=1/failed=0](screenshots/04-framework-demo-part2.png)

## 7. A 的设计决策与已知限制

1. **SPI 拆分**：把创建与作用域/生命周期/AOP 分成独立接口，使三人各写一个实现文件、按接口组合，
   代价是多一层间接调用和一组接口契约；D8 实测证明替换实现无需改 A 的代码。
2. **定义来源与实例创建解耦**：`register` 与 `scan` 都只写 `BeanDefinitionRegistry`，
   因此扫描是"新增来源"而非"第二套创建流程"，一致性由同一 `DefaultBeanFactory` 保证。
3. **失败不入缓存、标记复位**：创建栈用 `ArrayDeque`，还原路径时按入栈顺序逆序迭代；
   任一步失败都不写 singleton 缓存，回滚生命周期跟踪并弹栈，下一次请求可重试。
4. **扫描边界**：仅识别普通输出目录中直接标注 `@Component` 的具体类，按类简单名首字母小写命名；
   不扫描 JAR、模块路径、内部类或组合注解；同名定义明确报错。
5. **未做**：字段/Setter 注入、集合注入、`@ComponentScan` 开关、并发与事务；均不在任务书范围内。
6. 场地通知是内存替身，不发送真实邮件；演示输出来自真实容器，未伪造。

## 8. A 的个人贡献与总结

本节为《设计大作业》要求的"个人贡献和总结"，只列 A 本人实现与验证的内容；
B 的作用域/生命周期与图书业务、C 的代理/统计/命令队列由各自负责人汇总，不在此冒领。

### 8.1 代码贡献（A 主责文件）

| 范围 | 交付内容 | 位置 |
|---|---|---|
| 定义与注册 | 5 个注解、`BeanDefinition`、注册表、唯一名称与状态校验 | `core/annotation`、`core/definition` |
| 创建与注入 | 构造器反射创建、按类型候选、`@Qualifier`、缺失/歧义/类型不符异常、循环路径与失败标记复位 | `core/creation/BeanCreator`、`core/DefaultBeanFactory` |
| Context 外观 | `register`/`scan`/`start`/`getBean`/`close` 与状态机、`AutoCloseable` | `core/context/MiniApplicationContext` |
| 组件扫描（进阶） | `@Component` 限定目录扫描，只登记定义不实例化，统一进注册表 | `core/scan/ComponentScanner` |
| 场地业务 | 登记→回执→模拟通知，`@Qualifier` 选邮件，经接口代理调用，统计入口 | `demo-venue` 全部 |
| 集成接线（D8） | 默认引导代理由过渡实现切到 C 的真实 `AopProxyFactory`，并暴露统计装饰器入口 | `core/support/BootstrapComponents` |
| 综合演示（D12） | 注册/DI/循环/扫描/场地/统计五合一可运行入口 | `demo-venue/FrameworkDemo` |

### 8.2 测试贡献与真实结果

A 主责测试：`FrameworkCreationTest`（T01、T04–T07、T14）、`ScannerTest`、`ScanConsistencyTest`（D8 一致性 2 项）、
`VenueIntegrationTest`（V02）、`CoordinationTest`（SPI 调用顺序）、重复注册/缺失/多构造器/关闭后获取等异常用例。

- 第一周（A 单独）：13 个测试全部通过。
- 第二周（A 的 `a` 分支合并 B/C 后）：`mvn clean verify` = **46 个测试全部通过**
  （`minispring-tests` 42 + `demo-library` 4；0 失败、0 错误、0 跳过）。
- D12 综合演示五段全部成功，含循环路径 `a -> b -> a` 与"失败标记已复位"。

**A 主责测试类单独运行证据**（IDEA 测试结果面板，共 5 类 15 个测试全绿）：

| 测试类 | 测试数 | 证据截图 |
|---|---|---|
| FrameworkCreationTest（T01、T04–T07、T14） | 7 | `screenshots/06-framework-creation-test.png` |
| ScanConsistencyTest（D8 一致性） | 2 | `screenshots/07-scan-consistency-test.png` |
| ScannerTest（扫描） | 2 | `screenshots/08-scanner-test.png` |
| VenueIntegrationTest（V02 场地） | 2 | `screenshots/09-venue-integration-test.png` |
| CoordinationTest（SPI 调用顺序） | 2 | `screenshots/10-coordination-test.png` |

> 注：`VenueIntegrationTest` 截图中 `VenueService.reserve` 的 AOP 日志内中文显示为菱形，
> 是 IDEA 控制台编码（GBK）与 JVM UTF-8 输出不一致的显示问题，测试本身全部通过、功能正常；
> 将 IDE 的 `Editor → General → Console → Default Encoding` 设为 UTF-8 即可消除。

### 8.3 提交记录（`a` 分支）

| 提交 | 内容 |
|---|---|
| `ba044ec` | A 第一周：容器核心、场地登记与扫描 |
| `9ea9856` | A 第一周 README 成果与 D4–D7 交接 |
| `2933eb1` | 合并 C 第一周（代理/统计/命令队列） |
| `4d6bb4d` | A 第二周：集成、扫描一致性、冻结与演示 |
| `50f21cf`、`acc283f`、`85c545d` | 修正 IDE 静态警告与演示命令的终端兼容写法 |

> b 分支以快进方式合入（B 的 `fc414ca`、`41dfcf6`），A 未修改 B/C 的实现类。

### 8.4 文档与材料贡献

- `docs/A_week1_design_notes.md`：D1 接口契约、计算规则、第一版时序图与交接。
- `docs/A_week2_design_notes.md`（本文）：Bean 创建及注入时序图（真实三组件版）、
  Bean 获取计算规则、场地章节、D8–D14 演示证据、设计决策与个人总结。
- `README.md`：集成完成后的真实状态、两条演示命令与限制说明（供 C 汇总）。

### 8.5 个人总结

两周里我负责的是"定义与创建"这条主干：把 Bean 的登记、类型解析、构造器注入、循环检测与 Context
外观做成一条稳定链路，并用 D1 的 SPI 契约把它与 B 的作用域/生命周期、C 的代理/统计解耦。
最关键的收获是 D8——只需改一处引导装配（`BootstrapComponents.proxyFactory()`），
A 的容器代码零改动就让三方真实实现跑通，验证了"面向接口组合、各写各的实现文件"的设计确实降低了集成成本。
扫描作为进阶项，我没有另起一套创建流程，而是让它只生成定义、沿用同一个工厂，因此扫描与显式注册的行为天然一致，
这一点由 `ScanConsistencyTest` 用真实 AOP 验证。

协作上，我按分工只修改自己负责的文件：B/C 的实现类一行未改，DOCX 汇总、根构建与打包留给 C，
我只提供可复现的演示命令、设计材料和真实测试结果。集成中的两处真实缺陷（循环依赖路径反序、
IDE 静态警告与 PowerShell 命令写法）都已在自己的分支修复并回归。

已知限制如实记录：不支持字段/Setter 注入、集合注入与并发；扫描仅覆盖普通输出目录下的直接 `@Component` 类；
场地通知为内存替身。这些均不在任务书范围内或已在第 7 节说明，未把它们写成已完成。
