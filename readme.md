# CIA - Code Impact Analysis

面向 Java 的代码知识图谱提取工具。解析业务工程的 Java 源码、外部 Maven 依赖 Jar、MyBatis XML/注解、MyBatis-Plus、JdbcTemplate 中的 SQL，抽取 方法 → SQL → 表/列 的链路，构建图谱并（可选）写入 Neo4j 以支持查询与可视化。

本文件描述系统当前的整体功能、数据模型、架构与使用方法（已整合“应用/依赖建模、ownerId 统一、JDK 命名空间、版本级清理、Feign RPC 补全、GAV 缓存”等最新改动）。

## 功能特性
- 源码（AST）解析
  - 类/字段/方法/参数/注解
  - 方法间调用（含启发式与解析器分辨）
  - Spring MVC HTTP 映射（类/方法级 RequestMapping / GetMapping / …）
- SQL 提取
  - JdbcTemplate / NamedParameterJdbcTemplate（字符串拼接 / builder / lambda）
  - MyBatis-Plus（BaseMapper/IService、实体与表映射）
  - MyBatis XML / .sql 资源解析（JSQLParser 识别表/列、CRUD 与列角色）
- 字节码增强
  - 基于外部 Jar 的方法调用扩展（BFS 深度可配置，支持 allow/deny group 前缀）
  - 字节码侧识别 Feign/RPC 元数据（FeignClient / RequestMapping）
- 依赖与应用建模
  - 组件节点：Component(group:artifact)、ComponentVersion(group:artifact:version)
  - 模块/版本 → 组件版本：DEPENDS_ON（含冲突/仲裁元数据）
  - 应用（可部署模块 jar/war）：Application 节点
    - CONTAINS_MODULE：包含自身与“内部模块传递依赖闭包”（按 compile/provided/runtime 过滤）
    - USES：与所用 ComponentVersion 建立 USES（按 compile/provided/runtime 过滤）
- RPC 识别
  - AST 与字节码双路径补全 Feign RPC：CALLS_RPC、MAPS_TO_RPC
- 图谱落库
  - Neo4j（openCypher MERGE）
  - 按版本（versionId）清理并写入，保留跨版本共享组件

## 架构概览
- 入口：`parser/src/main/java/com/example/cia/parser/ParserApp.java`
  1) 模块发现：`ProjectScanner`（识别含 `src/main/java` 的模块）
  2) 依赖解析：`MavenDependencyResolver`（dependency:list/tree；过滤内部 reactor；收集 Jar 与冲突/仲裁）
  3) 解析：`ProjectParserImpl`（AST + 资源 SQL）
  4) 字节码扩展：`BytecodeSection`（外部调用、SQL、Feign 识别）
  5) 制图：`GraphModelBuilder` 分段驱动（见下）
  6) 落库：`GraphWriterFactory` → `Neo4jGraphWriter`
- 制图分段（graph/sections）
  - ClassAndMembersSection：Class/Field/Method/Parameter
  - AnnotationSection：注解綁定
  - MethodCallsSection：AST 调用、Feign RPC（AST 侧）
  - BytecodeSection：外部调用扩展、SQL 插件、Feign RPC（字节码侧）
  - SqlSection：SQL / 表 / 列、EXECUTES_SQL、SQL_TOUCHES_*
  - HttpSection：HTTP 服务建模
  - DependenciesSection：组件与组件版本、DEPENDS_ON
  - ApplicationSection：应用节点、CONTAINS_MODULE、USES
- 辅助与缓存
  - BytecodeGavResolver：
    - `JAR_ENTRY_CACHE`（Jar → entry 列表）
    - `PACKAGES_BY_JAR`（Jar → 包名集合），避免多模块重复扫包

## 数据模型（节点）
- Version(uid)
- Module(uid,name,groupId,artifactId,version,packaging,gav,ownerId)
- Application(uid,name,packaging,ownerId)
- Class(fqn,packageName,ownerId,…)
- Field(uid,declaringClass,type,ownerId,…)
- Method(uid,fqn,declaringClass,signature,ownerId,…)
- MethodParameter(uid,position,typeFqn,ownerId,…)
- Annotation(uid,name,qualifiedName,ownerId,…)
- SQL(uid,identifier,framework,crudType,rawSql,ownerId,…)
- DBTable(qualifiedName,schema,name,rawName,ownerId)
- DBColumn(qualifiedName,table,column,rawColumn,ownerId)
- HttpService(uid,urlPattern,httpMethods,handlerClass,handlerMethod,ownerId,…)
- RpcService(uid,serviceName,baseUrl,path,url,httpMethods,feignInterface,feignMethodFqn,ownerId)
- Component(key)
- ComponentVersion(gav)

所有“内部”节点统一 `ownerId=versionId`；外部方法/字节码/RpcService 来源于 Jar 时 `ownerId=GAV`；JDK 使用命名空间规则：
- 源码（AST）侧：ownerId=`<versionId>::JDK`
- 字节码侧：ownerId=`<gav>::JDK`
- JDK 方法不建立 BELONGS_TO（不归属于具体组件版本）

主键规则：
- Method.uid = `ownerId :: norm(methodFqn)`
- RpcService.uid = `ownerId :: rpc :: norm(methodFqn)`
- Component.key = `groupId:artifactId`
- ComponentVersion.gav = `groupId:artifactId:version`

## 数据模型（关系）
- 结构：HAS_MODULE、HAS_CLASS、DECLARES_METHOD、DECLARES_FIELD、HAS_PARAMETER、HAS_ANNOTATION
- 调用：RESOLVED_CALLS{source,lineNumbers}
- SQL：HAS_SQL、EXECUTES_SQL{source,framework,crudType}、SQL_TOUCHES_TABLE{crudType}、SQL_TOUCHES_COLUMN{roles,crudType}、HAS_COLUMN
- HTTP/RPC：HAS_HTTP_SERVICE、HANDLED_BY_METHOD{source,resolution}、CALLS_RPC{source}、MAPS_TO_RPC{source=FEIGN}
- 组件/应用：
  - (ComponentVersion)-[:OF]->(Component)
  - (Module|Version)-[:DEPENDS_ON{requestedVersion,resolvedVersion,scope,classifier,transitive,conflict,conflictVersions,componentKey}]->(ComponentVersion)
  - (Method)-[:BELONGS_TO]->(ComponentVersion)（仅“纯 GAV”方法）
  - (Application)-[:CONTAINS_MODULE]->(Module)（含传递闭包，按 scope 过滤）
  - (Application)-[:USES]->(ComponentVersion)（按 scope 过滤）

## 版本级清理（Neo4j）
写入前清理当前版本（含命名空间）：
- `MATCH (n) WHERE n.ownerId=$vid OR n.ownerId STARTS WITH $prefix DETACH DELETE n`
- `MATCH (v:Version {uid:$vid}) DETACH DELETE v`
- 其中 `prefix = versionId + "::"`，用于清理 `versionId::JDK` 等命名空间节点。
- Component/ComponentVersion 不写 ownerId，跨版本共享，不会被上述清理删除。

## 依赖解析
- MavenDependencyResolver：
  - `dependency:list` 收集 Jar 路径（排除 reactor）
  - `dependency:tree` 丰富冲突/仲裁信息
  - 解析结果转换为 ModuleComponentDependency（requested/resolved/scope/classifier/transitive/conflict/conflictVersions/jarPath）
- Application 的 CONTAINS_MODULE 与 USES：默认仅纳入 `compile/provided/runtime` 依赖

## 使用说明
1) 配置 `parser/src/main/resources/parser-config.yml`
- `versionId`: 本次解析唯一标识
- `sourceRoot`: 工程根目录
- `moduleIncludes`: 仅解析列出的模块（可选）
- `graphIngest`: Neo4j 写入配置（enabled/backend/uri/username/password/useEncryption/...）
- `bytecode`: 字节码分析配置（最大深度、允许/拒绝 group 前缀等）

2) 运行
- IDE 直接运行 `ParserApp.main`
- 或打包运行（示例）：
  - `mvn -q -DskipTests package`
  - 使用 JVM 运行 parser 模块并指定配置（如通过系统属性或默认路径加载）

3) 结果
- 控制台打印统计信息
- 若启用写库：图数据写入 Neo4j，可直接用 Cypher 查询。

## 典型查询（Cypher）
- 列出应用的内部模块
```
MATCH (a:Application {uid:$appUid})-[:CONTAINS_MODULE]->(m:Module)
RETURN m.name
```
- 列出应用使用的组件版本
```
MATCH (a:Application {uid:$appUid})-[:USES]->(cv:ComponentVersion)-[:OF]->(c:Component)
RETURN c.key, cv.gav
```
- 以应用为边界统计外部方法调用按组件聚合
```
MATCH (a:Application {uid:$appUid})-[:CONTAINS_MODULE]->(:Module)-[:HAS_CLASS|:DECLARES_METHOD*0..]->(m:Method)
MATCH (m)-[:BELONGS_TO]->(cv:ComponentVersion)-[:OF]->(comp:Component)
RETURN comp.key, count(*) ORDER BY count(*) DESC
```
- 方法 → SQL → 表链路（示例）
```
MATCH (m:Method {uid:$methodUid})-[:EXECUTES_SQL]->(s:SQL)-[:SQL_TOUCHES_TABLE]->(t:DBTable)
RETURN s.identifier, t.qualifiedName
```

## 性能与约束
- 字节码扩展深度可控（默认 >=1），并可通过 allow/deny group 前缀限定范围
- JAR → 包名集合与 entry 列表全局缓存，避免多模块重复扫描
- JDK 方法：不作为字节码“种子”，并以命名空间 ownerId 表示；不建立 BELONGS_TO
- Feign RPC 补全：AST 与字节码双路径，best-effort；如需关闭字节码侧补全可在配置中扩展开关（可选）
- Neo4j 写库默认按版本清理，保留组件节点跨版本共享

## 代码入口与主要类
- ParserApp：编排流程
- ProjectScanner / ModulePomParser：模块发现 / POM 解析
- MavenDependencyResolver：依赖收集（list/tree）
- ProjectParserImpl：AST 解析与资源 SQL 收集
- BytecodeGavResolver：GAV 归属与 Jar 快速索引
- GraphModelBuilder + GraphAccumulator：制图与聚合
- GraphWriterFactory / Neo4jGraphWriter：图数据写入（版本级清理）
- graph/sections：分段建模（Class/Annotation/MethodCalls/Bytecode/Sql/Http/Dependencies/Application）

---
如需补充更多查询示例或按场景（例如“接口全链路追踪”“组件影响面分析”“表血缘追溯”）组织脚本，可在 `docs/` 目录添加对应的 `.cypher` 示例文件。
## Spring Boot 运行
- 入口：`parser/src/main/java/com/example/cia/CiaApplication.java`
- 启动（根目录）：
  - 使用 Maven：`mvn -pl parser spring-boot:run`
  - 或打包再运行：`mvn -DskipTests package` 后执行 `java -jar parser/target/cia-parser-1.0.0-SNAPSHOT.jar`
- 配置：仍沿用 `parser-config.yml`（可放在工作目录或 classpath）。如需禁用 Neo4j 写入，请在该文件中设置 `graphIngest.enabled: false`。
- 引入其它组件：直接在 `parser/pom.xml` 添加相应 Spring Boot Starter（如 `spring-boot-starter-web`、`spring-boot-starter-validation` 等），并在 `com.example.cia` 包下添加配置/Bean。