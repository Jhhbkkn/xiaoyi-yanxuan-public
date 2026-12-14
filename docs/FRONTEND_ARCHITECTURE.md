# 前端架构

## 运行基线与版本

公开演示版使用 Node.js 22.12 或更高版本及 npm。关键版本均写入 `frontend/package.json` 与 `package-lock.json`。

| 技术 | 版本 | 选择理由 |
| --- | ---: | --- |
| Vue | 3.5.44 | 稳定 Composition API 基线 |
| Vite | 6.4.5 | 支持 Node 20；规避 Vite 8 可选 Stylus 依赖的审计问题 |
| TypeScript | 6.0.3 | Vite 模板兼容的稳定版本 |
| Vue Router | 4.6.4 | 支持 Vue 3.5 与 Node 20；未使用要求更高 Node 的 Router 5 依赖链 |
| Pinia | 4.1.0 | 只承载会话、权限和必要跨页状态 |
| Axios | 1.21.0 | 唯一 HTTP Client |
| Tailwind CSS | 4.3.4 | CSS-first Token 与 Vite 插件 |
| shadcn-vue CLI | 2.2.0（仅生成时） | 当前 Node 20 可运行；未作为运行时依赖保留 |
| Reka UI | 2.11.0 | 无障碍基础组件原语 |
| Lucide Vue | 1.66.0 | 唯一图标体系 |

`package.json` 对 Vite 的可选 Stylus 依赖设置安全版本覆盖；安装后 `npm audit` 为 0。

## 目录职责

```text
frontend/src/
├── api/             # 唯一 Axios 实例与未来按域 API 模块
├── components/ui/   # shadcn-vue 基础组件源码
├── features/        # 未来按 auth、school-search 等业务域组织
├── layouts/         # public / auth / admin 独立布局
├── router/          # 静态路由、元信息与守卫职责
├── stores/          # 必要的跨页状态
├── styles/          # 集中 Token 与全局样式
└── views/           # 路由入口，业务组件下沉到 features
```

## 路由与权限

公开、认证、管理三类页面使用独立 Layout。`requiresAuth` 和 `roles` 仅是未来访问控制元信息；当前守卫只更新标题和路由后焦点，不伪造登录流程。真正权限必须由 Spring Boot 接口校验，前端守卫不能成为安全边界。

## 状态与请求

- Pinia 当前只建立会话状态形状，不缓存页面列表或搜索结果。
- 搜索条件未来以 URL query 为真实来源，保证可分享与刷新恢复。
- `src/api/http.ts` 统一 base URL、10 秒超时、JSON 接受头与错误映射。
- 当前不读写 localStorage Token。Cookie/JWT 策略需在后端 API、CORS、CSRF 和撤销策略确定后实现。

## 延后决策

TanStack Table、图表库、完整表单方案、日期库、动态菜单、ORM 与认证策略均未引入。它们必须由对应业务阶段的真实需求驱动，且同类只选择一套。

## 2026-11-20：院校资料接入

院校列表通过`/api/universities/source-records/page`读取后端分页结果；分类包括985、非985的211、双非和第二轮双一流。详情通过URL编码校名调用单校接口，避免下载全库专业。双非与双一流标签可以同时出现，建设学科由后端原始核查资料提供。

`admissionMetrics.ts`统一读取字段原文、状态与结构化总分。待核对字段不参与图表，只有独立且有效的人数才计算录取率；临床医学三科考试使用300分制综合科目，原表第四列0占位不单列成科目。
