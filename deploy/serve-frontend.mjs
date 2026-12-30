#!/usr/bin/env node
// campus-loop 本地静态部署辅助：提供前端 dist + /api、/uploads 同源反向代理。
// 仅使用 Node 内置模块，无第三方依赖；课程演示/本地验收用途，不替代生产反向代理。
// 后端仅支持 http://（本地演示）；生产 HTTPS 由 Nginx 等反向代理负责。
import http from 'node:http'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const distDir = path.resolve(process.env.OPS_DIST || path.join(repoRoot, 'frontend', 'dist'))
const webPort = Number(process.env.OPS_WEB_PORT || 8081)
const backendUrl = new URL(process.env.OPS_BACKEND_URL || 'http://127.0.0.1:8080')

if (backendUrl.protocol !== 'http:') {
  console.error(`[serve-frontend] OPS_BACKEND_URL must use http:// (got ${backendUrl.protocol})；生产 HTTPS 请使用 Nginx 等反向代理`)
  process.exit(1)
}
if (!fs.existsSync(path.join(distDir, 'index.html'))) {
  console.error(`[serve-frontend] ${path.join(distDir, 'index.html')} 不存在；请先在 frontend 执行 npm run build，或设置 OPS_DIST`)
  process.exit(1)
}

const mime = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.gif': 'image/gif',
  '.svg': 'image/svg+xml',
  '.ico': 'image/x-icon',
  '.txt': 'text/plain; charset=utf-8',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2',
  '.ttf': 'font/ttf',
}

function fail(res, status, message) {
  if (res.headersSent) {
    res.destroy()
    return
  }
  res.writeHead(status, { 'content-type': 'application/json; charset=utf-8' })
  res.end(JSON.stringify({ code: status, message, data: null }))
}

function proxy(req, res) {
  const upstream = http.request(
    {
      protocol: backendUrl.protocol,
      hostname: backendUrl.hostname,
      port: backendUrl.port || 80,
      path: req.url,
      method: req.method,
      headers: { ...req.headers, host: backendUrl.host },
    },
    (up) => {
      if (res.headersSent) {
        up.resume()
        return
      }
      res.writeHead(up.statusCode || 502, up.headers)
      up.on('error', (err) => {
        console.error(`[serve-frontend] upstream response error: ${err.message}`)
        if (res.headersSent) res.destroy(err)
        else fail(res, 502, `后端不可用: ${err.message}`)
      })
      up.pipe(res)
    },
  )
  upstream.on('error', (err) => {
    console.error(`[serve-frontend] upstream error: ${err.message}`)
    fail(res, 502, `后端不可用: ${err.message}`)
  })
  req.on('error', (err) => upstream.destroy(err))
  req.pipe(upstream)
}

const server = http.createServer((req, res) => {
  let pathname
  try {
    pathname = decodeURIComponent((req.url || '/').split('?')[0])
  } catch {
    res.writeHead(400)
    return res.end('bad request')
  }
  if (pathname === '/api' || pathname.startsWith('/api/') || pathname === '/uploads' || pathname.startsWith('/uploads/')) {
    return proxy(req, res)
  }
  let file = path.resolve(distDir, `.${pathname}`)
  if (file !== distDir && !file.startsWith(distDir + path.sep)) {
    res.writeHead(403)
    return res.end('forbidden')
  }
  if (!fs.existsSync(file) || fs.statSync(file).isDirectory()) {
    file = path.join(distDir, 'index.html') // SPA history fallback
  }
  const ext = path.extname(file).toLowerCase()
  const stream = fs.createReadStream(file)
  stream.on('error', (err) => {
    console.error(`[serve-frontend] static file error: ${err.message}`)
    if (res.headersSent) res.destroy(err)
    else fail(res, 500, '静态文件读取失败')
  })
  stream.on('open', () => {
    res.writeHead(200, { 'content-type': mime[ext] || 'application/octet-stream' })
    stream.pipe(res)
  })
})

server.listen(webPort, '127.0.0.1', () => {
  console.log(`[serve-frontend] http://127.0.0.1:${webPort}`)
  console.log(`[serve-frontend] dist=${distDir}`)
  console.log(`[serve-frontend] proxy /api,/uploads -> ${backendUrl.origin}`)
})
