# 成员 C —— 第二周（D8–D14）冻结、集成与交付说明

> 本文件是 C 的第二周报告，与 `C_week1_design_notes.md`（D1–D7）配合。
> 对齐 A 的 `A_week2_design_notes.md` 与 B 的 `B_week2_delivery.md` 结构。
> 所有结论基于合并 `a`、`b` 分支后的真实代码与真实测试结果，不把未完成项算作已完成。

## 1. 第二周完成状态总览

| 日程 | 分工任务 | 代码证据 | 状态 |
|---|---|---|---|
| D8 | 借还命令顺序、失败继续、真实代理集成 | `RealProxyCommandIntegrationTest`（3 个用例，真实 `AopProxyFactory` + `MetricsBeanFactory` 装配） | 已完成并测试 |
| D9 | 冻结 AOP/统计/命令，核对构建与全部测试 | `mvn clean verify` 在纯 c 上：48 个测试，0 失败 0 跳过 | 已完成 |
| D10 | 交付两张必交图：C 模块结构图 + AOP 调用时序图 | `docs/c-module-structure.{mmd,svg,png}`、`docs/c-aop-sequence.{mmd,svg,png}` | 已完成并合入 c |
| D11 | 合并 a、b 到 c，统一 README，全量回归 | `git merge origin/main`（含 A 第二周）+ `git merge origin/b`（含 B 第二周），README 无冲突解决 | 已完成 |
| D12 | 三分支合并后全量回归 | `mvn clean verify`：**69 个测试全绿**（三分支集成最终数） | 已完成 |
| D13 | 运行真实演示入口看集成效果 | `LibraryApplication`（B 图书 + C AOP 默认链）、`FrameworkDemo`（A 场地 + C AOP + 统计） | 已验证 |
| D14 | 写 DOCX 章节、构建最终打包 | `MiniSpring_C_design.docx`（453KB，12 节含两张图）、`scripts/package.ps1 -GroupName 第三组` | 已完成 DOCX |

合并记录：
- `git merge origin/main`（0baef9c）→ 带来 A 全部第二周：`BootstrapComponents.proxyFactory()` 切到 `new AopProxyFactory()`，默认容器 AOP 链生效。README 一处冲突，以 A 融合版为基础保留。无 Java 代码冲突。
- `git merge origin/b`（894991e）→ 带来 B 第二周边界测试、BWeek2Demo、b-core-structure 图。**零冲突**。

## 2. D8：真实代理集成与命令队列

### 2.1 为什么需要真实装配

C 的第一周测试（T09–T13、命令队列）都依赖**替身**或**手动注入**的 `AopProxyFactory`。D8 的关键问题：**当 C 的代理/统计通过 A 的 `BootstrapComponents` 默认装配进真实容器后，能不能正确拦截 B 的业务方法？命令队列经代理链驱动业务时，轨迹、统计、异常传播是否符合预期？**

之前 A 的默认装配点返回的是过渡性的 `SimpleProxyFactory`（不挂真实日志/计时拦截器），所以 D6 集成测试是手动装配的。D8 让 A 切换默认装配点，C 用真实容器走通一次完整链。

### 2.2 `RealProxyCommandIntegrationTest` 三个用例

| 用例 | 验证点 | 结果 |
|---|---|---|
| `commandQueueKeepsOrderAndContinuesAfterFailureThroughRealProxy` | 命令队列在真实代理+统计装配下：借还顺序正确、单条失败（重复借书抛业务异常）后继续执行、命令调用不产生额外 `getBean` 次数 | 通过 |
| `proxyChainEmitsLogThenTimerForBothSuccessAndFailure` | 固定轨迹：成功借还 → `log: ENTER → timer: START → timer: END OK → log: EXIT`；业务异常 → `log: ENTER → timer: START → timer: END FAIL → log: EXIT`（两层 finally 都执行，异常原样传播） | 通过 |
| `monitoredBeanWithoutInterfaceFailsClearlyAndCountsAsFailedRequest` | 无接口却标注 `@Monitored`：`BeanCreationException` 清晰报错，同时统计的 `failed` +1 | 通过 |

### 2.3 与 B 的 `LibraryIntegrationTest` 的区别

| 维度 | B 的 `LibraryIntegrationTest` | C 的 `RealProxyCommandIntegrationTest` |
|---|---|---|
| 装配方式 | 走默认 Context（早期 `SimpleProxyFactory` 不挂真实拦截器） | 显式传入 `new AopProxyFactory(chain)` + `MetricsBeanFactory::new`，走**真实** C 组件 |
| 断言重点 | 业务语义正确性（借还状态、记录存储） | 代理轨迹、统计口径、异常传播、递归不计数 |
| 拦截器断言 | 依赖 `System.out` 解析 | 注入内存 `Logger` 写 `List<String>`，精确断言序列 |

### 2.4 D9 冻结范围

冻结范围：`core/aop`（`AopProxyFactory`、`ChainedMethodInvocation`、日志/计时拦截器）、`core/metrics`（`MetricsBeanFactory`、`BeanAccessStats`）、`demo-library/command`（命令抽象 + 借还命令 + `CommandExecutor`）。

冻结后 C 的修改原则：只接受缺陷修复，不再新增对外可观察的行为；核心类签名不变；SPI 契约不变。

## 3. D10：两张必交图

### 3.1 C 模块结构图

**目标**：把 C 负责的三个包（aop、metrics、command）画在一张图上，同时展示它们与 A/B 组件的**依赖方向**和**装配关系**。

**渲染过程的教训**：mermaid 本地 v11+ 是 ESM only + 浏览器库，需 jsdom 模拟 DOM + DOMPurify；本地 DOMPurify 补丁链层层报错；kroki.io 在 POST 吞换行导致解析失败；**最终方案**：直接用 `curl.exe --data-binary` 把纯 mmd 原始字节 POST 到 `kroki.io/mermaid/svg|png`，一次成功（SVG 75KB，PNG 183KB）。

**mmd 设计决策**：
- 去掉所有中文 `title`（本地 mermaid v11 对 Unicode title 解析有怪行为，kroki 也偶尔粘成一行）
- 依赖方向用单向箭头：`command → api`（不反向）、`aop/metrics → SPI`（不碰 demo 模块）
- 颜色 classDef：C 自己的类（蓝色）、依赖的 A SPI（绿色）、依赖的 B 接口（黄色）

**文件**：`docs/c-module-structure.{mmd,svg,png}`

### 3.2 AOP 调用时序图

**目标**：从外部 `getBean` 到业务方法返回的完整调用路径，**正常**和**异常**两条路径并存，同时展示 `MetricsBeanFactory` 装饰器位置和固定轨迹。

**关键设计**：
- 顶部 `MetricsBeanFactory`（装饰器）在最外，`DefaultBeanFactory` 在中间，`AopProxyFactory` 装饰在业务 Bean 上
- 正常路径：`total+1 → successful+1 → scope lookup → create → DI → lifecycle init → proxy decorate → 代理对象 → 责任链 → 目标唯一执行 → timer-end finally → log-exit finally → 返回`
- 异常路径：唯一区别是目标抛异常 → `total+1 → failed+1`，两层 finally 仍执行，异常原样穿出代理
- 尾部 Note 强调装饰器不变式：**构造器依赖递归解析不经装饰器**，不增加统计数

**坑**：mermaid sequenceDiagram 的 `Note over X: 多行文本` 会把换行当成新语句导致 parser 报 `got ','`。修复：把 Note 文本**合并成单行**。

**文件**：`docs/c-aop-sequence.{mmd,svg,png}`

## 4. D11–D14：合并集成与全量回归

### 4.1 合并策略：c 接收 a + b

之前 D9 时 c 已包含第一周的 b 合并痕迹（`3a96e2e`），但 b 第二周的 `LibraryBoundaryTest`、`BWeek2Demo`、`b-core-structure.png` 以及 a 第二周的 `BootstrapComponents` 装配点切换都不在 c 上。合并顺序：**先合 main（含 a 第二周），再合 b（含 b 第二周）**。

**关键变更核对**：A 修改了三个 C 负责的核心文件——全部是安全操作。

| 文件 | A 的改动 | 是否安全 |
|---|---|---|
| `BootstrapComponents.proxyFactory()` | 返回值从 `SimpleProxyFactory` 切换为 `new AopProxyFactory()` | ✅ 默认容器现在用 C 的真实 AOP 链 |
| `AopProxyFactory.Handler` 构造器 | 去掉未使用的 `BeanDefinition` 参数 | ✅ 死代码清理 |
| `MetricsBeanFactory` imports | 去掉未使用的 `MiniSpringException` | ✅ 死代码清理 |

核心逻辑（代理决策、链推进、装饰器计数）A 没有改。

### 4.2 README 冲突解决

合并 main 时 README 有一处冲突：
- `HEAD`（c）版：简单罗列"c 分支完成..."
- `incoming`（main/A）版：融合了三人两周成果、引用下方的 A/B 进展表、有交付打包章节

**决策**：**取 incoming 版本**（A 的融合版结构更好），在其基础上确认 C 的交付项都有引用。最终 README 中 C 的条目：

```
| 真实代理集成 | 命令队列经 C 的正式代理与统计装配驱动 B 的真实借还业务... | RealProxyCommandIntegrationTest |
| 交付工具 | 干净构建、按 surefire 报告核对真实测试数、源码包生成与结构自检 | scripts/package.ps1 |
```

加上 `scripts/package.ps1` 的 `-GroupName` 示例命令、下方"C 负责的设计模式"表、"D10 必交图"条目。

### 4.3 全量回归（三分支最终数）

执行命令：`mvn clean verify`（JDK 21，Maven 3.9.16）。

```
demo-library    8 tests    (LibraryBoundaryTest 4 + LibraryServiceTest 4)
minispring-tests 61 tests  (A 7 + B 10 + C 25 + 集成 19)
──────────────────────────
总计          69 tests    0 failures, 0 errors, 0 skipped ✅
BUILD SUCCESS
```

C 直接负责 25 个：`AopProxyTest`(9)、`CommandQueueTest`(6)、`MetricsTest`(5)、`RealProxyCommandIntegrationTest`(3)、`CoordinationTest`(2)。

### 4.4 真实演示运行

**LibraryApplication**（B 图书业务 + C 默认 AOP 链）：
```
[AOP-LOG] ENTER  DefaultLibraryService.borrow args=[B-001, 13800000000, STUDENT]
[AOP-TIME] START DefaultLibraryService.borrow
[AOP-TIME] END   DefaultLibraryService.borrow OK 25.616 ms
[AOP-LOG] EXIT   DefaultLibraryService.borrow result=BORROWED:B-001:13800000000:DUE=2026-12-30
审计事件: 2     ← B 的审计监听器
短信通知: 2     ← B 的短信适配器
```
`BootstrapComponents.proxyFactory()` 默认返回 `AopProxyFactory`，B 的业务方法 `@Monitored` 标注被自动拦截。

**FrameworkDemo**（A 场地框架 + C AOP + 统计）：
```
== 2. 构造器 DI + Qualifier ==
   [AOP-LOG] ENTER  VenueService.reserve args=[DEMO-1, 实验楼 302, 小周]
== 4. 限定目录扫描 ==
   扫描后是 JDK 代理: true   ← 真实代理生效
== 5. 场地登记 + 访问统计 ==
   访问统计: total=1, success=1, failed=0
```
C 的 `AopProxyFactory`、`MetricsBeanFactory` 在 A 的完整容器里和平共处。

## 5. 已知限制（第二周确认）

第一周提出的 7 条限制在合并三分支后仍然成立，无新增限制：

1. 只支持 JDK 接口代理，不引入 CGLIB；无接口却标注 `@Monitored` 会明确失败。
2. 只识别**实现类 public 方法**上的 `@Monitored`，不读取接口方法上的注解。
3. 拦截器顺序由装配列表决定，未实现 `@Order`；默认顺序固定为日志外层、计时内层。
4. 日志与计时默认写 `System.out`，未接入日志框架；测试通过注入 `Logger` 记录器断言。
5. 统计只保证单线程语义；`AtomicLong` 不做跨线程快照一致性，`snapshot()` 不是强一致快照。
6. 命令队列单线程顺序执行，失败继续但不回滚已成功命令，也不支持撤销/重放。
7. `BootstrapComponents.proxyFactory()` 现在已切到 `AopProxyFactory` ✅；默认容器不再使用过渡性 `SimpleProxyFactory`。

## 6. AI 使用说明（第二周）

声明范围：**核心逻辑代码均自行实现**，AI 用于工具链、文档、debug、Git 操作。

| 环节 | AI 协助内容 | 自己完成的部分 |
|---|---|---|
| **Mermaid 渲染工具链** | mermaid + jsdom 本地渲染链的 DOMPurify 补丁、ESM vs CommonJS 差异、`securityLevel: 'loose'` 绕过 | 两张图的 mmd 源码设计（节点、连线、classDef、rect 分块）、去掉中文 title 避免解析器 bug、kroki 作为最终方案的决策 |
| **PowerShell 编码** | `Get-Content` 默认 GBK 读 UTF8 文件导致换行损坏，AI 提示加 `-Encoding UTF8` | 发现编码问题、验证修复、git diff 确认内容正确 |
| **Git 合并冲突解决** | c → main 合并的 README 三处冲突，AI 分析冲突两侧分别改了什么 | 冲突分析、策略决策（以 HEAD 还是 incoming 为基础）、最终文本审定、force push 回滚 |
| **Git 推送网络** | Windows 下 GitHub 偶尔 413/connection reset，AI 提示加 `-c http.version=HTTP/1.1` | 推送策略、重试节奏、决定不提前 force push main |
| **代码 review（被动）** | A 切 `BootstrapComponents.proxyFactory()` 时，AI 在合并后第一时间发现并列出 diff | 对 A 的变更做验证（3 个文件都是安全清理）、确认 AOP 链实际在演示输出里生效 |
| **DOCX 生成** | docx-js 的 `ImageRun` 参数、CJK 字体配置、表格 width/PERCENTAGE vs DXA | 12 节报告的章节结构、逐节内容、两张图的插入位置、字体/间距/表格样式调整 |

**未使用 AI 的核心部分**：`AopProxyFactory` 代理决策逻辑、`ChainedMethodInvocation.proceed()` 链推进、`MetricsBeanFactory` 装饰器计数规则与递归隔离、`RealProxyCommandIntegrationTest` 的三用例设计与断言、README 冲突解决的文本定稿——这些都自己写。

## 7. 个人总结

### 7.1 两周主要收获

1. **接口隔离的真实力量**：C 的所有组件（代理、装饰器、命令）都只依赖 A/B 冻结的 SPI/API，不碰对方实现。合并三分支后 A 改了三个 C 负责的文件，**全是安全清理和装配点切换**，核心逻辑一行没动。B 的业务内部迭代（状态机、借期策略、事件通知）C 完全不知情，命令层零改动适配。
2. **设计模式不是模板是约束**：之前背代理/装饰器/命令只是应试。这次需要同时使用三种模式并保证它们组合后不冲突——装饰器不改变作用域语义、代理只增强 `@Monitored` 方法、命令不耦合业务状态。`MetricsBeanFactory` 的「递归不计数」不变式最考验组合能力：A 的 `DefaultBeanFactory` 在构造器依赖注入时内部递归调用自己的 `getBean`，我必须让这些内部调用绕过装饰器。
3. **测试驱动设计（反向）**：`t11_monitoredBeanInjectedByInterfaceIsProxyAndImplClassGetFails` 这个用例最初只是想验证"接口注入仍拿到代理"，跑的时候发现"按实现类获取代理"会抛 `ClassCastException`，把它升级成显式失败提示的测试，反过来约束了 `MiniApplicationContext` 的类型匹配逻辑。
4. **合并时才暴露的协作问题**：D9 时以为冻结就没事了，D11 合并 main 才发现 `BootstrapComponents.proxyFactory()` 还是 `SimpleProxyFactory`（不是 bug，是 A 还没来得及切换）。这提醒我：**冻结 ≠ 集成**，冻结是各自模块的事，集成要有人从容器入口走到业务出口验证一遍。

### 7.2 遇到的困难与解决

| 困难 | 耗时 | 解决方式 | 反思 |
|---|---|---|---|
| mermaid 本地渲染链层层报错（DOMPurify → getBBox → ESM） | ~4 小时 | 放弃本地，改用 `curl.exe --data-binary` 发原始字节到 kroki.io，一次成功 | 浏览器库强行跑在 Node 里成本太高。先用在线服务验证，再考虑本地 |
| README 三处合并冲突两边都有道理 | ~1 小时 | 以 incoming（main/A 融合版）为基础，保留好的结构，追加 C 最新交付项 | README 必须有人持续维护统一版本，不能每个人改自己那段 |
| 自己误把 main 合进去后 force push 回滚 | ~30 分钟 | `git reset --hard` + `--force-with-lease`，两 revert 反向提交 | 合并前一定要等用户确认；revert 会让历史更乱，force push 更干净 |
| PowerShell 默认 GBK 读 UTF8 mmd，换行被吞导致 mermaid 粘成一行 | ~30 分钟 | 显式加 `-Encoding UTF8` | Windows 开发默认编码陷阱，每个可能涉及编码的命令都要检查 |
| Windows 下 Git push 偶发 413/connection reset | ~15 分钟 | `-c http.version=HTTP/1.1` + 重试 | 网络问题不要过度解读，先试简单的 fix |

### 7.3 与 A/B 的协作

**与 A**：框架核心 vs 横切能力。A 负责 Context、BeanFactory、扫描；C 做 AOP、统计。边界清晰但有一处交集——`BootstrapComponents.proxyFactory()` 默认返回值。C 提出四参数构造方案，A 采纳并在合并 main 时切换，零冲突完成集成。A 的第二周提交里还有一个细节：`BootstrapComponents` 注释里感谢了 C 的 D8 工作（历史引导代码保留、默认容器切到真实实现）——这种互相认可让协作非常顺畅。

**与 B**：业务 vs 命令队列。`LibraryOperations` 接口签名双方在 D1 就冻结了，之后 B 内部怎么实现（状态机、学生/教师借期区别、事件通知、短信适配器）C 都不关心，命令层完全适配。合并时两个分支的 `LibraryOperations.java` blob 完全相同——接口冻结的力量。

**最重要的一条教训**：**不要假设对方会按你期望的方式写代码，但可以确保自己的代码在对方改变实现后仍然工作。** C 的所有组件都做到了这一点。

### 7.4 对 MiniSpring 的整体理解

MiniSpring 不是"从零造一个 Spring"的大工程，而是一个**教学切片**——它只实现了 Spring 最核心的三件事：Bean 创建与 DI、作用域与生命周期、AOP 代理。去掉了自动配置、条件装配、事件总线（B 做了简化版）、SpEL、数据绑定等所有高级特性，把每一个设计决策都暴露在你面前：

- 为什么需要 `BeanDefinition` 而不是直接反射 `class`？**因为你需要注册时就知道元数据，实例化时才创建对象。**
- 为什么代理要分"外部引用"和"内部 target"？**因为 `@Destroy` 需要拿到原始对象，而外部调用者看到的应该是被增强过的代理。**
- 为什么装饰器要单独一层而不是把统计逻辑塞进工厂？**因为工厂只关心创建和 DI，统计是横切关注点。**

回答这些问题比实现功能本身更有价值。MiniSpring 最精妙的设计是**把三个人的工作用接口拼起来**，没有一个人需要改另一个人的代码，却能在容器里无缝协作。这就是为什么合并时只遇到 README 冲突——Java 代码层面三人实现完全解耦。
