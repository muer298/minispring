# MiniSpring

MiniSpring 是一个面向学习与课程设计的轻量级 IoC 容器项目，使用 Java 21 和 Maven，从零实现 Bean 定义与创建、依赖注入、作用域与生命周期管理、JDK 动态代理以及访问统计等核心能力，并通过场地登记和图书借阅两个示例模块进行验证。

## 项目结构

```text
minispring-core/    核心容器与框架能力（A 定义/创建/扫描 + B 作用域/生命周期 + C 代理/统计）
demo-venue/        场地登记示例（A）
demo-library/      图书借阅示例（B 业务 + C 命令队列）
minispring-tests/  集成与验收测试
docs/              各成员设计与交付说明
```

## 环境要求

- JDK 21
- Maven 3.9 或更高版本
- Git

## 获取项目

```bash
git clone https://github.com/muer298/minispring.git
cd minispring
```

## 构建与测试

在项目根目录运行（JDK 21）：

```bash
mvn clean verify
```

当前集成代码包含成员 A、B、C 的两周成果：A 的定义/创建/DI/扫描/场地与第二周集成冻结，
B 的作用域/生命周期/图书借还/事件/通知/审计/可替换短信及第二周边界与演示，C 的代理/统计/命令队列与 D6 打包工程。
默认容器已装配 C 的真实 AOP 代理与 B 的真实生命周期；统计通过四参数构造可选接入。
JDK 21 下全量测试为 **56 个测试、0 失败、0 错误、0 跳过**，包含“B 图书业务 → C 正式代理与 Metrics”及短信供应商替换的真实集成测试。

## 交付与打包

```powershell
powershell -ExecutionPolicy Bypass -File scripts/package.ps1 -GroupName 第三组
```

脚本依次执行：干净构建 → 从 surefire 报告核对真实测试数量（出现失败、错误、跳过或零测试即判为不通过）
→ 生成 `dist/MiniSpring源代码.zip` 并自检结构（根目录为 `pom.xml`、`README.md` 与四个模块，不含 `target/`）
→ 若项目根目录存在 `MiniSpring项目设计文档.docx`，再生成 `<组名>_MiniSpring.zip`（恰好两个文件）。
`dist/` 已在 `.gitignore` 中排除。

## 分支与集成状态

三个成员分支均从 A 第一周提交 `9ea9856` 分叉；`b`、`c` 为兄弟关系。A 的第二周工作合入 `a`，
C 的第二周工作（含 D6 打包脚本、D8 真实代理集成）合入 `main`；本次将 `a` 合并回 `main`，
两分支最终指向同一集成版本。D1 冻结的 SPI 被三方共同遵守，`LibraryOperations` 接口字节级一致，
仅 README 因两分支各自重写而需人工融合，其余文件自动合并成功。

```text
665d9da Merge branch 'c'（main：C 第二周）
4d6bb4d feat(a): A 第二周集成/扫描一致性/冻结与演示（a）
2933eb1 merge(c): 集成成员C第一周代理/统计/命令队列
fc414ca feat(b): complete first-week scope lifecycle and library
9ea9856 docs: 在 README 写明成员A第一周成果与D4-D7交接
ba044ec feat(a): 完成成员A第一周容器核心、场地登记与扫描
```

## 演示命令

### 框架综合演示（成员 A，D12：注册/DI/循环/扫描/场地）

```bash
mvn -q -pl demo-venue -am package
java "-Dfile.encoding=UTF-8" -cp "demo-venue/target/classes;minispring-core/target/classes" edu.course.demo.venue.FrameworkDemo
```

依次演示：按名称/接口查找、构造器 DI + `@Qualifier`、循环依赖完整路径与失败标记复位、
限定目录扫描（扫描阶段不实例化、扫描后 DI/`@Init`/真实代理生效）、场地登记 + 真实 AOP + 访问统计。

### 场地登记（成员 A）

```bash
java "-Dfile.encoding=UTF-8" -cp "demo-venue/target/classes;minispring-core/target/classes" edu.course.demo.venue.VenueApplication
```

真实输出（`@Monitored` 的 `reserve` 经 C 的日志/计时链，下面为终端命令的输出模式）：

```text
回执: 场地已登记:A-801:教学楼 201
登记总数: 1
通知 -> 小林 : 场地已登记:A-801:教学楼 201
```

### 图书借还（成员 B + C 命令队列）

```bash
mvn -q -pl demo-library -am package
java "-Dfile.encoding=UTF-8" -cp "demo-library/target/classes;minispring-core/target/classes" edu.course.demo.library.LibraryApplication
```

输出一次学生借阅、一次归还，以及 2 条审计事件和 2 条模拟短信。设计见
[`docs/B_week1_design_notes.md`](docs/B_week1_design_notes.md)。

### B 第二周综合演示（作用域/销毁/借还/状态/短信替换）

```bash
mvn -q -pl demo-library -am package
java "-Dfile.encoding=UTF-8" -cp "demo-library/target/classes;minispring-core/target/classes" edu.course.demo.library.BWeek2Demo
```

依次演示 singleton/prototype、初始化与逆序销毁、prototype 不自动销毁、学生/教师借期、
失败无副作用、状态迁移、审计/短信，以及不修改业务代码替换短信供应商。完整讲解见
[`docs/B_week2_delivery.md`](docs/B_week2_delivery.md)。

> Windows 下 classpath 分隔符用 `;`；Linux/macOS 换成 `:`。设计文档与演示输出中的中文，
> 建议加 `"-Dfile.encoding=UTF-8"`。**参数要带引号**：PowerShell 会把不带引号的 `-Dfile.encoding=UTF-8`
> 拆开（报"找不到主类 .encoding=UTF-8"），bash 下带引号也无影响，因此统一写成带引号的单行命令。

## 第一周进展（成员 A）

按《MiniSpring_项目架构与三人两周分工》中 A 的分工，D1–D3 与 D5–D7 中属于 A 的部分已完成：

| 项目 | 已完成内容 | 位置 / 证据 |
|---|---|---|
| 定义与注册 | 5 个注解、`BeanDefinition`、`BeanDefinitionRegistry`、唯一名称与状态检查 | `minispring-core/.../annotation`、`definition` |
| 创建与 DI | 单 public 构造器反射创建、按类型候选、`@Qualifier`、缺失/歧义/类型不符报错、循环路径与标记复位 | `creation/BeanCreator`、`DefaultBeanFactory` |
| 外观与状态机 | `register` / `start` / `getBean(String,Class)` / `close` / 统计快照入口，`AutoCloseable` | `context/MiniApplicationContext` |
| 进阶选做扫描 | `ctx.scan(pkg)`、`@Component`、目录模式、只生成定义不实例化、统一走注册表 | `scan/ComponentScanner` |
| 场地登记 | `VenueOperations`、`VenueService`、`VenueStore`、邮件/校园两种模拟通知、可运行入口 | `demo-venue` |
| 测试 | T01、T04–T07、T14、V02、重复注册/缺失/多构造器/关闭后获取、扫描、SPI 顺序 | `minispring-tests` |
| 设计材料 | D1 接口契约、计算规则、Bean 创建时序图、真实结果、限制与交接 | [`docs/A_week1_design_notes.md`](docs/A_week1_design_notes.md) |

## 第一周进展（成员 B）

| 项目 | 已完成内容 | 位置 / 证据 |
|---|---|---|
| 作用域 | singleton 缓存、prototype 每次创建、目标/对外引用分离 | `core/scope/DefaultScopeManager`、`ManagedBean` |
| 生命周期 | Init、失败恢复、单例跟踪、Destroy 逆序清理、异常继续、重复关闭 | `core/lifecycle/DefaultLifecycleManager` |
| 图书业务 | 借还接口、状态校验、学生/教师借期、记录与内存存储 | `demo-library` 的 `model`、`state`、`strategy`、`service` |
| 事件与通知 | 同步成功事件、审计监听器、通知监听器、短信适配器 | `demo-library` 的 `event`、`notification` |
| 容器集成 | 真实构造器 DI、singleton、生命周期与业务演示 | `LibraryApplication`、`LibraryIntegrationTest` |
| 测试 | T02、T03、T08、T15—T18 及销毁/失败边界 | `ScopeLifecycleTest`、`LibraryServiceTest` |

## 第二周进展（成员 A，已在 a）

| 日程 | 完成内容 | 位置 / 证据 |
|---|---|---|
| D8 | 默认引导代理由过渡 `SimpleProxyFactory` 切换为 C 的真实 `AopProxyFactory`，并提供统计装饰器入口；A 的容器代码零改动 | `core/support/BootstrapComponents` |
| D8 | 扫描与显式注册在 DI、`@Init`、`@Destroy`、真实代理、singleton 与重名处理上的一致性验证 | `ScanConsistencyTest`（2 个测试） |
| D9 | 冻结 Context/创建/扫描/场地与 D1 七个 SPI；全量回归通过 | `mvn clean verify` |
| D10 | Bean 创建及注入时序图（真实三组件版本）、Bean 获取计算规则（最终版）、场地章节 | [`docs/A_week2_design_notes.md`](docs/A_week2_design_notes.md) |
| D11–D12 | 框架综合演示入口：注册/DI/循环/扫描/场地/统计，附真实输出 | `demo-venue/FrameworkDemo` |
| D13–D14 | 修复扫描演示组件的接口约束问题并回归；核对最终证据与包版本 | 本文档 + 设计说明 |

设计材料：[`docs/A_week2_design_notes.md`](docs/A_week2_design_notes.md)。
T02/T03/T08、T09–T13、T15–T18 分别由 B、C 负责，本分支不冒领其结果。

## 第二周进展（成员 B）

| 日程 | 完成内容 | 位置 / 证据 |
|---|---|---|
| D8 | 补齐缺失图书、非法类型、空参数、错误归还人和生命周期回调契约边界；短信供应商真实可替换 | `LibraryBoundaryTest`、`ScopeLifecycleTest`、`LibraryIntegrationTest` |
| D9 | 冻结 Scope/Lifecycle 与图书业务；JDK 21 全量 56 个测试通过 | `mvn clean verify`、`docs/evidence/B_week2_verification.txt` |
| D10 | 框架核心结构图、借阅计算规则、完整图书业务章节及逐类代码讲解 | `docs/b-core-structure.*`、`docs/B_week2_delivery.md` |
| D11 | 同环境核查借还、通知、事件、生命周期清理与正式 AOP/Metrics | B 第二周验证记录 |
| D12 | 可运行综合演示：作用域、逆序销毁、借还、状态、失败路径和短信替换 | `demo-library/.../BWeek2Demo.java` |
| D13 | 修复适配器依赖具体短信类的问题并完成全量回归；校正文档测试数 | `SmsNotificationAdapter`、README、本说明 |
| D14 | 完成设计决策、个人贡献、个人总结及最终验收清单 | `docs/B_week2_delivery.md` |

B 第二周交付材料：[`docs/B_week2_delivery.md`](docs/B_week2_delivery.md)。

## 接口与集成交接

### D1 已冻结的接口契约（实现者按此实现，不改他人实现类）

| 接口 | 包 | 实现者 | 必须遵守的约定 |
|---|---|---|---|
| `BeanFactory` | `core.spi` | A 的 `DefaultBeanFactory`；C 的 `MetricsBeanFactory` | 装饰器与真实实现同接口；内部递归依赖不走装饰器 |
| `ScopeManager` | `core.spi` | B | `lookup` 返回已缓存 singleton；`store` 对 prototype 是 no-op；只存成功对象 |
| `ManagedBean` | `core.spi` | B 使用 | 同时保存 `target`（销毁用）与 `external`（可能是代理） |
| `LifecycleManager` | `core.spi` | B | `initialize` 成功后才跟踪；`onCreationFailed` 回滚；`destroyAll` 逆序且单项失败继续 |
| `ProxyFactory` | `core.spi` | C | 输入已初始化 target，返回原对象或 JDK 接口代理；无接口却需增强要报清晰异常 |
| `MethodInterceptor` / `MethodInvocation` | `core.spi` | C | 日志外层、计时内层；`proceed()` 推进且目标只执行一次；异常原样传播 |
| `BeanAccessStatsProvider` | `core.context` | C 的 `MetricsBeanFactory` | 只读快照；读取统计本身不计数 |

调用顺序：`register/scan [A]` → `start [A]` → 外部 `getBean [A]` → `Metrics [C]` → `DefaultBeanFactory [A]`
→ `ScopeManager.lookup [B]` → `BeanCreator [A]`（递归依赖走内部工厂）→ `initialize [B]` → `decorate [C]`
→ `store [B]` → 返回；`close [A]` → `destroyAll [B]` → `clear`。

需要统计的装配入口：

```java
MiniApplicationContext ctx = new MiniApplicationContext(
        BootstrapComponents.scopeManager(),    // B
        BootstrapComponents.lifecycleManager(),// B
        BootstrapComponents.proxyFactory(),    // C 真实 AOP
        BootstrapComponents.metricsDecorator());// C 统计装饰器
```

### 当前已知限制

- 扫描只识别普通编译输出目录中直接标注 `@Component` 的具体类，按简单名首字母小写命名；
  不扫描 JAR、模块路径、内部类或组合注解；重名明确报错。
- `@Monitored` 只能增强实现了接口的 Bean；标注在普通类上会被 C 的代理工厂明确拒绝。
- 场地通知为内存测试替身，不发送真实邮件；演示输出来自真实容器，未伪造。
- 容器按任务书只要求单线程正确性；不支持字段/Setter/集合注入、`@ComponentScan` 开关、并发与事务。

## 开发约定

- 当前在 `a` 分支集成与验证，提交前运行全量 `mvn clean verify` 并如实记录结果。
- 核心模块不依赖 Spring、Guice 或具体业务模块。
- 不修改他人负责的实现类；联调问题按归属修复，不重复实现别人的功能。
- 如实记录尚未完成或尚未验证的功能，不把未运行的测试写成通过。
