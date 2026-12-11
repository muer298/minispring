# MiniSpring

MiniSpring 是一个面向学习与课程设计的轻量级 IoC 容器项目。项目计划使用 Java 21 和 Maven，从零实现 Bean 定义与创建、依赖注入、作用域与生命周期管理、JDK 动态代理以及访问统计等核心能力，并通过场地登记和图书借阅两个示例模块进行验证。

## 计划中的项目结构

```text
minispring-core/    核心容器与框架能力
demo-venue/        场地登记示例
demo-library/      图书借阅示例
minispring-tests/  集成与验收测试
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

当前 `c` 分支已包含三人第一周成果并完成 `b` 分支合并：A 完成 Bean 创建、DI、扫描和场地登记；
B 完成作用域、生命周期、图书借还、事件、通知、审计与短信适配；
C 完成 JDK 接口代理、日志/计时责任链、访问统计装饰器与命令队列。
JDK 21 下共 48 个测试全部通过。

## 交付与打包

```powershell
powershell -ExecutionPolicy Bypass -File scripts/package.ps1 -GroupName 第三组
```

脚本依次执行：干净构建 → 从 surefire 报告核对真实测试数量（出现失败、错误、跳过或零测试即判为不通过）
→ 生成 `dist/MiniSpring源代码.zip` 并自检结构（根目录为 `pom.xml`、`README.md` 与四个模块，不含 `target/`）
→ 若项目根目录存在 `MiniSpring项目设计文档.docx`，再生成 `<组名>_MiniSpring.zip`（恰好两个文件）。
`dist/` 已在 `.gitignore` 中排除。

## 场地登记演示

```bash
mvn -q -pl demo-venue -am package
java -cp "demo-venue/target/classes;minispring-core/target/classes" edu.course.demo.venue.VenueApplication
```

（Linux/macOS 下把 classpath 分隔符 `;` 换成 `:`。）

预期输出：

```text
回执: 场地已登记:A-801:教学楼 201
登记总数: 1
通知 -> 小林 : 场地已登记:A-801:教学楼 201
```

## 图书借还演示

```bash
mvn -q -pl demo-library -am package
java -cp "demo-library/target/classes:minispring-core/target/classes" edu.course.demo.library.LibraryApplication
```

预期会输出一次学生借阅、一次归还，以及 2 条审计事件和 2 条模拟短信。完整设计、代码映射和测试证据见
[`docs/B_week1_design_notes.md`](docs/B_week1_design_notes.md)。

## 第一周进展（成员 B，已合入）

| 项目 | 已完成内容 | 位置 / 证据 |
|---|---|---|
| 作用域 | singleton 缓存、prototype 每次创建、目标/对外引用分离 | `core/scope/DefaultScopeManager`、`ManagedBean` |
| 生命周期 | Init、失败恢复、单例跟踪、Destroy 逆序清理、异常继续、重复关闭 | `core/lifecycle/DefaultLifecycleManager` |
| 图书业务 | 借还接口、状态校验、学生/教师借期、记录与内存存储 | `demo-library` 的 `model`、`state`、`strategy`、`service` |
| 事件与通知 | 同步成功事件、审计监听器、通知监听器、短信适配器 | `demo-library` 的 `event`、`notification` |
| 容器集成 | 真实构造器 DI、singleton、生命周期与业务演示 | `LibraryApplication`、`LibraryIntegrationTest` |
| 测试 | T02、T03、T08、T15—T18及销毁/失败边界 | `ScopeLifecycleTest`、`LibraryServiceTest` |

## 第一周进展（成员 A）

按《MiniSpring_项目架构与三人两周分工》中 A 的分工，D1–D3 与 D5–D7 中属于 A 的部分已完成：

| 项目 | 已完成内容 | 位置 / 证据 |
|---|---|---|
| 定义与注册 | 5 个注解、`BeanDefinition`、`BeanDefinitionRegistry`、唯一名称与状态检查 | `minispring-core/.../annotation`、`definition` |
| 创建与 DI | 单 public 构造器反射创建、按类型候选、`@Qualifier`、缺失/歧义/类型不符报错、循环路径与标记复位 | `creation/BeanCreator`、`DefaultBeanFactory` |
| 外观与状态机 | `register` / `start` / `getBean(String,Class)` / `close` / 统计快照入口，`AutoCloseable` | `context/MiniApplicationContext` |
| 进阶选做扫描 | `ctx.scan(pkg)`、`@Component`、目录模式、只生成定义不实例化、统一走注册表 | `scan/ComponentScanner` |
| 场地登记 | `VenueOperations`、`VenueService`、`VenueStore`、邮件/校园两种模拟通知、可运行入口 | `demo-venue` 全部 |
| 测试 | T01、T04–T07、T14、V02、重复注册/缺失/多构造器/关闭后获取、扫描、SPI 顺序 | `minispring-tests` 4 个测试类 |
| 设计材料 | D1 接口契约、计算规则、Bean 创建时序图、真实结果、限制与交接 | `docs/A_week1_design_notes.md` |

**A 提交时的执行结果**（JDK 21.0.12.1，Maven 3.9.16，命令 `mvn clean verify`）：
13 个测试，0 失败 / 0 错误 / 0 跳过。B 合入后当前分支的结果见 B 的设计说明。

## 第一周进展（成员 C，已合入）

| 项目 | 已完成内容 | 位置 / 证据 |
|---|---|---|
| 接口代理 | JDK 动态代理；只增强实现类 public 方法上的 `@Monitored`；无接口却需增强报清晰异常 | `core/aop/AopProxyFactory`、`ChainedMethodInvocation` |
| 责任链 | 日志外层、计时内层；`proceed()` 推进且目标只执行一次；异常原样传播、两层 finally 均执行 | `LoggingInterceptor`、`TimingInterceptor` |
| 访问统计 | 装饰 `BeanFactory`；外部 `getBean` 计数、内部递归不计数、快照只读 | `core/metrics/MetricsBeanFactory` |
| 命令队列 | 统一 `LibraryCommand` + 借/还命令 + 内存顺序执行器；单条失败不阻塞后续 | `demo-library/command` |
| 真实代理集成 | 命令队列经 C 的正式代理与统计装配驱动 B 的真实借还业务，并断言完整拦截轨迹 | `RealProxyCommandIntegrationTest` |
| 交付工具 | 干净构建、按 surefire 报告核对真实测试数、源码包生成与结构自检 | `scripts/package.ps1` |
| 设计材料 | 契约、四模型、模式、测试证据、限制与交接 | [`docs/C_week1_design_notes.md`](docs/C_week1_design_notes.md) |

## 接口与后续集成交接

### 各自接手什么

| 成员 | 需要实现 / 完成 | 主要位置 | 负责测试 |
|---|---|---|---|
| B | 已完成 `ScopeManager`、`LifecycleManager` 的真实实现、图书借阅与短信适配 | `minispring-core` 中 B 的目录、`demo-library` | T02、T03、T08、T15–T18及生命周期边界已通过 |
| C | `ProxyFactory`、日志/计时拦截器与责任链、`MetricsBeanFactory`；命令队列；构建与打包 | `minispring-core` 中 C 的目录、`demo-library/command`、根 pom | T09–T13、无接口却标注 `@Monitored`、命令队列、全量 `mvn clean verify` |
| A | 保持 `register`/DI/Context/扫描/场地代码不变；负责接线、联调与 D7 全量回归 | A 的既有文件，仅装配入口 | T01、T04–T07、T14 已通过；联调失败按归属修复 |

### D1 已冻结的接口契约（B/C 直接实现，不要改对方或 A 的实现类）

| 接口 | 包 | 实现者 | 必须遵守的约定 |
|---|---|---|---|
| `BeanFactory` | `core.spi` | A 的 `DefaultBeanFactory`；C 的 `MetricsBeanFactory` | 装饰器与真实实现同接口；内部递归依赖不走装饰器 |
| `ScopeManager` | `core.spi` | B | `lookup` 返回已缓存 singleton；`store` 对 prototype 必须是 no-op；只存成功对象 |
| `ManagedBean` | `core.spi` | B 使用 | 同时保存 `target`（销毁用）与 `external`（可能是代理） |
| `LifecycleManager` | `core.spi` | B | `initialize` 成功后才跟踪；`onCreationFailed` 回滚；`destroyAll` 逆序且单项失败继续 |
| `ProxyFactory` | `core.spi` | C | 输入已初始化 target，返回原对象或 JDK 接口代理；无接口却需增强要报清晰异常 |
| `MethodInterceptor` / `MethodInvocation` | `core.spi` | C | 日志外层、计时内层；`proceed()` 推进且目标只执行一次；异常原样传播 |
| `BeanAccessStatsProvider` | `core.context` | C 的 `MetricsBeanFactory` | 只读快照；读取统计本身不计数 |

调用顺序：`register/scan [A]` → `start [A]` → 外部 `getBean [A]` → `Metrics [C]` → `DefaultBeanFactory [A]`
→ `ScopeManager.lookup [B]` → `BeanCreator [A]`（递归依赖走内部工厂）→ `initialize [B]` → `decorate [C]`
→ `store [B]` → 返回；`close [A]` → `destroyAll [B]` → `clear`。

### 集成步骤

1. B、C 各自实现上述接口，**不要修改** `DefaultBeanFactory`、`MiniApplicationContext` 或对方的实现类。
2. 把装配入口从无参构造改为四参数构造（`core.support` 的过渡实现保留在仓库中但不再使用）：

   ```java
   MiniApplicationContext ctx = new MiniApplicationContext(
           bScopeManager,                         // B
           bLifecycleManager,                     // B
           cProxyFactory,                         // C
           factory -> new MetricsBeanFactory(factory)); // C
   ```

3. 场地登记与图书借阅分别用真实组件跑通；A 的 13 个测试必须仍然通过。
4. 每次联调失败记录「输入、预期、实际、复现命令」，由故障归属人修复，不重复实现别人的功能。

### D4–D7 验收清单

- **D4**：接 B/C 组件；场地经真实容器执行；A 接上统计入口并验证外部请求只计一次。
- **D5**：A 回归循环路径/标记恢复与异常测试；B 完成 Destroy 逆序与异常继续；C 完成 T09–T13。
- **D6**：场地集成完成；扫描结果统一进入注册表；图书接真实容器；命令队列接真实借还接口。
- **D7**：三人全量回归，`mvn clean verify` 留下真实结果；未通过项列明责任人、复现步骤与下次修复时间。

### 当前已知限制

- `new MiniApplicationContext()` 已使用 B 的真实作用域和生命周期；代理仍暂用 `core.support` 的过渡实现，
  待 C 分支集成后替换为正式 AOP 实现。
- 扫描只识别普通编译输出目录中直接标注 `@Component` 的具体类，按简单名首字母小写命名；
  不扫描 JAR、模块路径、内部类或组合注解；重名明确报错。
- 场地通知为内存测试替身，不发送真实邮件；代理轨迹由测试替身记录，C 的真实日志/计时拦截器待集成。
- 容器按任务书只要求单线程正确性；不支持字段/Setter/集合注入。

## 开发约定

- 各成员在独立分支提交可集成、可验证的版本，合并前运行所属模块测试。
- 核心模块不依赖 Spring、Guice 或具体业务模块。
- 不修改他人负责的实现类；问题按归属修复。
- 如实记录尚未完成或尚未验证的功能，不把未运行的测试写成通过。
