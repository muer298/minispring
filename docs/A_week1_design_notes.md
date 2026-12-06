# 成员 A —— 第一周（D1–D7）设计与交付说明

> 本文件是 A 的报告草稿与 B/C 对接契约，不是最终提交的 DOCX 设计文档。
> 最终报告由 C 汇总；A 负责其中的「Bean 创建及注入时序图」「Bean 获取计算规则」和框架层设计决策记录。

## 1. 本周范围与完成状态

| 分工（见项目架构 PDF） | 本周交付 | 状态 |
|---|---|---|
| 定义与创建：注册、类型解析、构造器 DI、Qualifier、循环检测 | `minispring-core` 中 definition / creation / DefaultBeanFactory | 已完成并测试 |
| Context 统一入口、容器状态机、外观模式 | `context.MiniApplicationContext` | 已完成并测试 |
| 进阶选做 A：限定目录 `@Component` 扫描 | `annotation.Component`、`scan.ComponentScanner`、`ctx.scan(...)` | 已完成并测试 |
| 场地登记全部业务 | `demo-venue` 六个类与可运行入口 | 已完成并测试 |
| T01、T04–T07、T14、注册/查找异常、扫描测试 | `minispring-tests` 四个测试类 | 13 个测试全部通过 |
| D4/D6 与 B/C 真实组件集成 | **尚未完成**：B/C 的实现尚未进入本仓库 | 已提供 SPI 契约与装配入口，待集成 |

## 2. D1 接口契约（B/C 按此实现，互不修改对方实现类）

| 接口 / 类型 | 包 | 定义者 | 实现者 | 关键约定 |
|---|---|---|---|---|
| `BeanFactory` | `core.spi` | A | A 的 `DefaultBeanFactory`；C 的 `MetricsBeanFactory` | 两种 `getBean` 形式；装饰器与真实实现同接口 |
| `ScopeManager` | `core.spi` | A | B | `lookup` 返回已缓存 singleton；`store` 对 prototype 必须是 no-op |
| `ManagedBean` | `core.spi` | A | B 保存/使用 | 同时保留 `target`（用于 `@Destroy`）与 `external`（可能是代理） |
| `LifecycleManager` | `core.spi` | A | B | `initialize` 成功后才跟踪单例；`onCreationFailed` 回滚；`destroyAll` 逆序且单项失败继续 |
| `ProxyFactory` | `core.spi` | A | C | 输入已初始化的 target，返回原对象或 JDK 接口代理；无接口却需增强要报清晰异常 |
| `MethodInterceptor` / `MethodInvocation` | `core.spi` | A | C 实现拦截器与链推进 | 固定顺序：日志外层、计时内层；异常原样传播 |
| `BeanAccessStatsProvider` | `core.context` | A | C 的 `MetricsBeanFactory` | `snapshot()` 返回不可变快照，读取本身不计数 |

**调用顺序（A 协调，不另起第二套创建/缓存机制）**

```text
register / scan [A] → BeanDefinitionRegistry
start [A] → RUNNING
外部 getBean [A] → MetricsBeanFactory [C] 计一次
              → DefaultBeanFactory [A] → ScopeManager.lookup [B]
              → BeanCreator [A]（递归依赖走内部工厂，不经装饰器）
              → LifecycleManager.initialize [B] → ProxyFactory.decorate [C]
              → ScopeManager.store [B] → 返回 external
close [A] → LifecycleManager.destroyAll [B] → ScopeManager.clear
```

**集成时只需替换装配入口：**

```java
MiniApplicationContext ctx = new MiniApplicationContext(
        bScopeManager,          // B 的 ScopeManager 实现
        bLifecycleManager,      // B 的 LifecycleManager 实现
        cProxyFactory,          // C 的 ProxyFactory 实现
        factory -> new MetricsBeanFactory(factory)); // C 的装饰器
```

`core.support` 下的 `SimpleScopeManager` / `SimpleLifecycleManager` / `SimpleProxyFactory` / `BootstrapComponents`
是 A 为「B/C 未合入前可运行验证」准备的**过渡实现**，不是最终组件；集成后不要再使用。

## 3. 四模型（A 负责部分）

### 3.1 问题模型

业务开发者重复做四件事：记住有哪些类、手动 `new` 并排构造器参数、决定对象复用还是新建、在业务方法外面加日志/计时。
MiniSpring 把它们拆成三条职责：**发现/注册回答「哪些类纳入容器、叫什么」**；创建/装配回答「按什么构造器和依赖创建」；
使用/管理回答「singleton/prototype 如何取、何时回调、是否增强」。
A 负责前两条与统一入口；B/C 负责第三条中的两块。所以 `register()` 只保存 `BeanDefinition`，绝不实例化；
扫描器也只是新的定义来源，不能自己 `new` 对象，更不能让 `core` 反向依赖 demo 业务模块。

### 3.2 计算模型（Bean 获取规则）

| 输入 / 当前状态 | 判定与状态变化 | 结果 |
|---|---|---|
| `register` 时状态 ≠ NEW | 拒绝 | `IllegalStateException` |
| 名称已存在 | 不得覆盖 | `DuplicateBeanDefinitionException` |
| `getBean(String)` 名称未注册 | 精确匹配失败 | `NoSuchBeanException` |
| `getBean(Class<T>)` 候选数 = 0 / >1 | 按 `type.isAssignableFrom(beanClass)` 计算 | 缺失 / `AmbiguousBeanException` |
| 候选已解析但实际对象是接口代理 | 请求具体类不可赋值 | `BeanTypeMismatchException`，提示按接口获取 |
| 命中 singleton 缓存 | 直接返回缓存的 `external` | 同一对外引用，不再创建/初始化 |
| 创建栈已含该名称 | 栈尾→头还原路径并追加当前名称 | `CircularDependencyException("A -> B -> A")` |
| public 构造器数量 ≠ 1 | 拒绝猜测构造器 | `BeanCreationException` |
| 参数有 `@Qualifier` | 按名称取 Bean，再校验类型可赋值 | 名称缺失 / 类型不符均明确失败 |
| 参数无 `@Qualifier` | 走内部工厂按类型解析 | 不注入 null，不支持值类型/可选依赖 |
| 创建/初始化/增强任一步失败 | 不写入 singleton 缓存；回滚跟踪；创建栈弹栈 | 原异常上抛，下一次可重试 |
| `close()` | 仅第一次生效；按成功初始化逆序销毁 | 重复调用无副作用 |

统计不变式（C 实现）：`totalRequests = successfulRequests + failedRequests`；外部 `getBean` 每次计一次，内部递归不计数。

### 3.3 执行模型：Bean 创建及注入时序图

```mermaid
sequenceDiagram
    participant App as 应用
    participant Ctx as MiniApplicationContext [A]
    participant Met as MetricsBeanFactory [C]
    participant BF as DefaultBeanFactory [A]
    participant Sc as ScopeManager [B]
    participant Cr as BeanCreator [A]
    participant Lf as LifecycleManager [B]
    participant Px as ProxyFactory [C]

    App->>Ctx: register(name, class, scope)
    Ctx->>BF: 保存 BeanDefinition（不 new 对象）
    App->>Ctx: start()
    App->>Ctx: getBean(VenueOperations.class)
    Ctx->>Met: 外部请求（此处计一次）
    Met->>BF: getBean(type)
    BF->>Sc: lookup(name)
    alt 已缓存 singleton
        Sc-->>BF: ManagedBean.external
    else 未缓存
        BF->>Cr: create(def, 内部 BF, 创建栈)
        Cr->>BF: 递归解析构造器依赖（不经装饰器）
        BF->>Sc: 取得/创建依赖对象
        Cr-->>BF: target
        BF->>Lf: initialize(target, def)
        BF->>Px: decorate(target, def)
        Px-->>BF: target 或接口代理
        BF->>Sc: store(name, target + external)
    end
    BF-->>Met: external
    Met-->>Ctx: external（成功/失败计数）
    Ctx-->>App: external
    Note over BF,Cr: 失败路径：不 store、回滚生命周期跟踪、创建栈弹栈、异常原样传播
    App->>Ctx: close()
    Ctx->>Lf: destroyAll()（成功初始化顺序逆序）
    Ctx->>Sc: clear()
```

### 3.4 结构模型

- `minispring-core` 只依赖 JDK；不含任何 demo 包，也不引用 Spring/Guice。
- `demo-venue` → `minispring-core`；`demo-library` → `minispring-core`；`minispring-tests` → 全部模块。
- 显式 `register` 与扫描 `scan` 共用 `BeanDefinitionRegistry`，后面统一由 `DefaultBeanFactory` 创建，
  因此开启扫描不会改变初始化、代理和作用域语义。
- 数据对象（如 Book、借阅记录）由业务代码直接 new；只有需要容器管理生命周期/增强的协作组件才注册为 Bean。

## 4. 测试计划与真实结果

真实命令：`mvn clean verify`（JDK 21.0.12.1，Maven 3.9.16）。结果：**13 个测试，0 失败，0 错误，0 跳过**。

| 编号 | 测试类 / 方法 | 结果 |
|---|---|---|
| T01 | `FrameworkCreationTest.registersAndLooksUpByNameAndInterface` | 通过 |
| T04 | `FrameworkCreationTest.resolvesConstructorDependencyAndReusesSingleton` | 通过 |
| T05 | `FrameworkCreationTest.reportsAmbiguityWithoutQualifier` | 通过 |
| T06 | `FrameworkCreationTest.qualifierSelectsExactNameAndRejectsBadNameOrType` | 通过 |
| T07 | `FrameworkCreationTest.reportsFullCyclePathAndResetsCreationMarks` | 通过 |
| T14 | `VenueIntegrationTest.venueReceiptRecordAndNoticeAreCorrect` | 通过 |
| V02 | `VenueIntegrationTest.venueServiceIsAProxyAndInterceptorRunsOnce` | 通过 |
| 异常 | 重复注册、缺失 Bean、多个 public 构造器、关闭后获取、状态非法 | 通过 |
| 扫描 | `ScannerTest`：扫描后 DI 与 @Init 一致、扫描阶段不实例化、重名报错 | 通过 |
| 契约 | `CoordinationTest`：create → init → proxy → store 顺序、失败不入库且标记复位 | 通过 |

场地演示真实输出：

```text
回执: 场地已登记:A-801:教学楼 201
登记总数: 1
通知 -> 小林 : 场地已登记:A-801:教学楼 201
```

## 5. 已知限制与交接事项

1. B/C 的真实实现尚未合入，当前 `MiniApplicationContext()` 使用 `core.support` 过渡组件；
   D4 起改用第 2 节的四参数构造函数，A 的代码无需修改。
2. T02/T03/T08、T09–T13、T15–T18 分别由 B、C 负责；本分支不冒领这些测试结果。
3. 扫描只识别普通输出目录中直接标注 `@Component` 的具体类，按类简单名首字母小写命名；
   不扫描 JAR、模块路径、内部类或组合注解；重复扫描同名会明确报错（已写测试）。
4. 容器按任务书只要求单线程正确性；未实现 `@ComponentScan` 注解驱动的开关、集合注入、字段/Setter 注入。
5. 场地通知是内存测试替身，不发送真实邮件；拦截器轨迹由测试替身记录，C 的真实日志/计时拦截器待集成。
6. 设计决策记录（框架层）：把「创建」和「作用域/生命周期/AOP」拆成 SPI，
   是为了让三人各写一个实现文件、按接口组合而不是互相调用实现类；代价是多一层间接调用和一组接口约定。
