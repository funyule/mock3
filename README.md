# mock3

内部 Mock 服务。当前切片提供项目、接口和静态响应，以及按项目前缀访问的 Mock 入口。

## 本地启动

需要 JDK 8、Maven 和 MySQL。

```bash
# 创建数据库和账号后，用环境变量启动。未设置时默认连接本机 mock3 库。
export MYSQL_HOST=127.0.0.1
export MYSQL_PORT=3306
export MYSQL_DATABASE=mock3
export MYSQL_USER=mock3
export MYSQL_PASSWORD=mock3
export NACOS_ENABLED=false

mvn -DskipTests package
java -jar target/mock3-1.0-SNAPSHOT.jar
```

管理界面：http://127.0.0.1:8080/

Mock 地址：`/mock/{项目前缀}{接口路径}`。`/fake/{项目前缀}{接口路径}` 仍可用。

响应体可以是静态 JSON，也可以是 Mock.js 模板，例如 `@name`、`@email`、`@datetime` 和 `"items|2"`。模板在服务端用 Mock.js 生成。自定义 JavaScript 会被拒绝。运行需要 Java 8 的 Nashorn。

表结构见 `src/main/resources/db/schema.sql`。应用启动时会执行其中的 `CREATE TABLE IF NOT EXISTS`。

## Docker Compose

Docker 可用时：

```bash
docker compose up --build
```

应用发布在 8080，MySQL 与应用一起启动。Nacos 默认关闭；需要注册时设置 `NACOS_ENABLED=true` 和 `NACOS_ADDR`。

## 本切片尚未包含

请求头/查询/正文匹配与优先级和兜底、正式登录与项目权限、带命中规则和耗时的请求日志、完整规则编辑器、HTTP 调试器。
