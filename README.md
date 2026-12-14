# 小怡研选 · 公开演示版

Vue 3 + Spring Boot 的考研院校资料浏览、对比与择校方案演示。演示院校、分数、计划和人数均为合成示例，仅用于体验界面与 API。演示版使用内存数据库，重启后会恢复初始数据。AI、邮件发送默认关闭。

## 本地运行

需要 Java 17+、Node.js 22.12+、npm 和 OpenSSL。下列命令分别在两个终端运行。

**后端**

```sh
cd backend
export JWT_SECRET="$(openssl rand -base64 32)"
./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

**前端**

```sh
cd frontend
npm ci
npm run dev
```

打开 [http://localhost:5173](http://localhost:5173)。在院校库搜索“星湾”或“云桥”，打开院校详情，选择“计算机技术”条目加入对比。后端提供 [演示院校列表 API](http://localhost:8080/api/universities/source-records)。

## 检查

```sh
(cd backend && ./mvnw test)
(cd frontend && npm test && npm run build)
```

- [后端架构](docs/BACKEND_ARCHITECTURE.md)
- [前端架构](docs/FRONTEND_ARCHITECTURE.md)
- [院校对比](docs/COMPARISON_PAGE.md)
- [第三方声明](THIRD_PARTY_NOTICES.md)

本仓库的第三方代码按各自许可证分发。项目自有代码的开源许可证由项目权利人另行确定。
