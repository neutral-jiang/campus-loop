# frontend — 校园循环经济交易平台前端

## 技术栈
Vue 3 + Vite + TypeScript + Element Plus + Pinia + Vue Router + Axios + ECharts

## 环境要求
- Node.js LTS（本机已验证 v26.15.1 / npm 11.21.3）
- 包管理器 npm

## 常用命令
```bash
# 安装依赖
npm install

# 本地开发（默认端口 5173）
npm run dev

# 生产构建（类型检查 + 打包）
npm run build

# 预览构建产物
npm run preview
```

## 代理约定
开发环境通过 Vite 代理转发到后端（默认 `http://localhost:8080`），不在页面硬编码后端地址：

| 前缀 | 用途 | 代理目标 |
|---|---|---|
| `/api` | 后端接口 | `http://localhost:8080` |
| `/uploads` | 商品图片等静态上传资源 | `http://localhost:8080` |

## 目录结构
```
src/
├─ api/              每个后端模块一个接口文件（请求层 http.ts）
├─ views/            按业务模块分页面
├─ components/common 公共组件
├─ layouts/          公共布局
├─ router/           路由与登录守卫
├─ stores/           登录态与全局状态
├─ styles/           公共样式
├─ types/            与后端接口对应的类型
└─ utils/           公共工具
```

## 说明
- 除注册、登录、公开公告和公开商品查询外，请求需携带 `Authorization: Bearer <token>`，由 `api/http.ts` 统一注入。
- A 域 #5 已合入 main：登录/注册、登录态写入、公告公开/管理端、管理员用户管理、角色路由守卫已接入；会员中心由 D-01 提供（PR #34）。
- 商品骨架页仍为 B 域待实现的临时占位，未接入真实商品/分类接口；`/uploads` 静态资源代理待 B 域上传功能落地后联调。
