# Third-Party Notices

核验日期：2026-11-07。Commit SHA 来自 GitHub 默认分支的实际 HEAD；许可证来自对应 Commit 的 `LICENSE`。

| 项目 | 来源仓库 | Commit SHA | 许可证 | 使用路径 | 修改情况 |
| --- | --- | --- | --- | --- | --- |
| shadcn-vue | https://github.com/unovue/shadcn-vue | `7c4b0c1a015e950171ce4394a595626142f4e57b` | MIT | `frontend/src/components/ui/` | CLI 按需生成 10 组组件；使用本项目 Token 与格式 |
| kaoyan-navigator-skill | https://github.com/mcxiaoxiao/kaoyan-navigator-skill | `c3ee142638b963a0f95e3edd67046efbc722c60f` | MIT | `docs/data/`、`tools/data-quality/` | 三份规范和校验脚本经改编，增加追踪与口径字段 |
| v3-admin-vite | https://github.com/un-pany/v3-admin-vite | `c2c895d71d571e9c18c2453fa85469a479c79fc6` | MIT | 无直接复制；见 `docs/REUSE_DECISIONS.md` | 仅参考职责划分，代码重新实现 |
| china-university-admission | https://github.com/EvanYao826/china-university-admission | `da15c3d3ce94b6e9bd20c0f1ed41739607300682` | MIT | 无直接复制；见 `docs/REUSE_DECISIONS.md` | 仅参考参数模型，未复制代码或数据 |
| Spring Security Samples | https://github.com/spring-projects/spring-security-samples | `4ba57d40caff723b84ee309c9c7505ea0a824734` | Apache-2.0 | `backend/src/main/java/**/security/` | 仅参考官方 JWT 登录与过滤链模式，业务代码重新实现 |
| MyBatis-Plus Samples | https://github.com/baomidou/mybatis-plus-samples | `2f143ddfcf92d0a71d1241d1bb32d7c4185a6f2e` | Apache-2.0 | `backend/` | 仅参考分页和 Mapper 配置方式；依赖版本由 `pom.xml` 锁定 |
| JJWT | https://github.com/jwtk/jjwt | `fb71496164c71442d08adec4571d9616ed5e1b8d` | Apache-2.0 | `backend/src/main/java/**/security/JwtService.java` | 通过 Maven 使用 0.13.0，并按官方 API 自行实现令牌服务 |

## shadcn-vue MIT License

Copyright (c) 2023 unovue

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## kaoyan-navigator-skill MIT License

Copyright (c) 2026 kaoyan-navigator-skill contributors

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

Apache-2.0 全文见上述仓库的 `LICENSE`，以及 https://www.apache.org/licenses/LICENSE-2.0 。后端 Maven 依赖的精确版本由 `backend/pom.xml` 锁定，前端 npm 依赖由 `frontend/package-lock.json` 锁定；发布前应由依赖清单生成工具再次导出完整归属清单。
