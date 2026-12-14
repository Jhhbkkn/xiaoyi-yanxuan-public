# 后端架构与数据口径

## 分层

- Controller：HTTP 参数、权限入口、统一响应。
- Service：业务规则、事务、查询组合与数据存在性校验。
- Mapper：MyBatis-Plus 基础映射和少量明确 SQL。
- Entity：数据库表映射。
- Flyway：结构版本与初始数据版本。
- Security：JWT 解析、用户加载、角色鉴权。

包名按业务域拆分为 `auth`、`user`、`university`、`admission`、`favorite`、`profile`、`admin`，避免把所有 Controller/Service 混放在同一目录。

## 核心数据关系

```text
university 1 ── n college
university 1 ── n admission_offering 1 ── n offering_subject
university 1 ── n admission_annual_record
university 1 ── n source_document
app_user   n ── n role（通过 user_role）
app_user   n ── n admission_offering（通过 favorite）
```

`admission_offering` 表示某年招生目录中的一个可选方向；`admission_annual_record` 表示官方公告在某个统计口径下的历年事实。两者不强制一一对应，因为旧公告可能只给学院线或方向名称，没有六位专业代码。

## 空值和比例口径

- `NULL`：官方未公开、网页不可访问、或当前材料尚未核验。
- `0`：只有官方明确给出零时才允许写入。
- `unified_plan_or_difference`：可能是明确统考计划，也可能只是“目录计划减推免”的差额，必须结合 `plan_basis` 与 `notes` 判断。
- `retest_admit_ratio`：只保存已有证据支持的值，不从缺失人数倒推。
- `source_key` / `source_url`：用于回到来源表或原公告复核。

## 权限边界

- 公开：院校、招生方向、历年信息查询。
- 普通用户：公开能力 + 个人收藏。
- 管理员：普通用户能力 + 院校和招生方向维护。
- 管理员不内置默认密码，只能用启动环境变量首次创建。

## 当前边界与下一步

这是后端 MVP，不等于最终课程设计全部功能。下一阶段应优先补：

1. 前端接入真实登录、查询和收藏接口。
2. 管理员页面及来源证据查看。
3. 密码重置、个人资料修改、退出时的前端 Token 清理。
4. 可审核的 Excel 导入批次，而不是直接覆盖正式表。
5. 院校对比与统计图表接口。

## 个人中心资料（V5）

`app_user` 与 `user_profile`、`user_exam_goal` 均为一对一关系。ProfileController 只接收当前认证用户，ProfileService 在事务中保存两张资料表。保存和首次导入锁定所属用户行，避免并发创建；导入只在资料不存在时执行，不能覆盖已有资料。字段长度、选项、学历与年级联动、年份及头像白名单均由后端校验。详见 `PROFILE_API.md`。

## 211 资料层（V6）

`source_school_record.is_211` 标记 211，985 同时具有该标记。`source_college_record.campus` 保存校区。列表 category=211 查询非 985 的 211 院校。原始资料与核查状态经资料接口传给前端。


## 双非与双一流资料（V7）

`source_school_record.is_double_first_class`用于第二轮双一流筛选。`category=double-non`由is_985和is_211同时为false定义，允许与双一流重叠；建设学科从原始JSON中读取。

单校详情与兼容全量接口复用相同映射，并在只读事务中读取学校、学院、专业和字段。单校查询在每条SQL中按校名限定，避免加载全库。字段detail返回原有结构化分数，同时保留raw、status、shared；异常代码、专业课年份及跨列合并说明由原始JSON补充。
