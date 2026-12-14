# API Modules

真实 API 契约确认后，按业务域建立请求模块；所有模块复用 `../http.ts`，不得自行创建第二个 Axios 实例。
