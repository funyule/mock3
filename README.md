# mock3

内部 Mock 平台。管理界面用来维护项目、接口和规则。Mock 调用地址不需要登录。

每个项目有独立入口 `/mock/{项目前缀}`。`/fake/{项目前缀}` 仍可用。相同路径可以出现在不同项目中。

## 当前能力

- 创建、编辑、删除项目，并启用或停用项目。停用后该项目的 Mock 地址不再返回已保存的响应。
- 创建、编辑、复制、删除接口，并启用或停用接口。接口列表显示名称、方法、路径和状态。
- 规则可以设置方法、路径、路径参数、查询、请求头和请求体条件。匹配方式支持精确、模糊和正则。同一方法和路径可以有多条规则，优先级高的先匹配，未命中时返回兜底响应。
- 响应可以设置状态码、响应头和响应体。响应体可以是静态 JSON，也可以是 Mock.js 模板，例如 `@name`、`@email`、`@datetime` 和 `"items|2"`。模板在服务端生成。自定义 JavaScript 会被拒绝。运行需要 Java 8 的 Nashorn。
- 规则编辑器支持 JSON 编辑、高亮、格式化、校验和预览。保存后，下一次 Mock 请求立即生效，不必重启。
- HTTP 调试器可以发送方法、URL、查询、请求头和请求体，并显示状态码、响应头、格式化后的响应体和命中规则。
- 请求记录保存时间、路径、方法、命中规则、状态码和耗时。普通用户只能看到自己有权限的项目记录。
- 管理界面和管理接口需要登录。角色分为管理员和普通用户。管理员可以管理全部项目和用户，并设置项目成员的查看或编辑权限。普通用户只能打开自己所属的项目。查看权限不能修改项目或接口。

## 本地启动

需要 JDK 8、Maven 和 MySQL。

```bash
export MYSQL_HOST=127.0.0.1
export MYSQL_PORT=3306
export MYSQL_DATABASE=mock3
export MYSQL_USER=mock3
export MYSQL_PASSWORD=mock3
export NACOS_ENABLED=false

mvn -DskipTests package
java -jar target/mock3-1.0-SNAPSHOT.jar --spring.profiles.active=local
```

管理界面：http://127.0.0.1:8080/

Mock 地址：`/mock/{项目前缀}{接口路径}`。

未设置数据库环境变量时，默认连接本机 `mock3` 库。Nacos 默认关闭。

表结构见 `src/main/resources/db/schema.sql`，其中包括 `mock_user` 和 `mock_project_member`。应用启动时执行其中的 `CREATE TABLE IF NOT EXISTS`。如果这两张表还不存在，启动时的登录初始化也会补建。本地演示用户在用户表为空时写入。登录口令通过环境变量提供，不要写进仓库。

## Docker Compose

Docker 可用时：

```bash
docker compose up --build
```

应用发布在 8080，MySQL 与应用一起启动。Compose 把 `src/main/resources/db/schema.sql` 挂到 MySQL 的初始化目录，因此首次建库会创建业务表、用户表和项目成员表。已有数据卷不会重新执行初始化脚本；这种情况下由应用启动脚本补齐缺失的表和字段。Nacos 默认关闭；需要注册时设置 `NACOS_ENABLED=true` 和 `NACOS_ADDR`。
