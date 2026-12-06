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

当前 `feature/a-core-creation-venue` 分支包含成员 A 的第一周成果：Bean 注册/查找、构造器 DI、
Qualifier、循环依赖检测、Context 外观、限定目录扫描、场地登记示例及相关测试，共 13 个测试全部通过。
B 的作用域/生命周期与图书借阅、C 的代理/统计与命令队列尚未合入；详见 `docs/A_week1_design_notes.md`。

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

## 开发约定

- `main` 分支保存可集成、可验证的版本。
- 各成员在独立功能分支开发，通过合并请求集成到 `main`。
- 核心模块不依赖 Spring、Guice 或具体业务模块。
- 提交前应运行所属模块测试，并如实记录尚未完成或尚未验证的功能。
