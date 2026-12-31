# JaCoCo 覆盖率核对记录（2026-12-30）

- 代码：`main@611bde2`（#41 OPS、#44 契约、#45 C-02、#46 D-02、#47 C-01、#48 报告初稿、#49 QA-03 文档、#52 QA-02 复测、#54 QA-02 收尾、#55 QA-01 全链路、#56 QA-02 后续、#57 #53 关闭记录已合入）
- 环境：Temurin **JDK 21.0.13.1**，Maven 3.9.11，Spring Boot 3.3.5
- 命令：`mvn -B verify`
- 结果：**BUILD SUCCESS**，160 tests，0 failures/errors，JaCoCo check 通过
- 原始 CSV：[`jacoco-2026-12-30.csv`](jacoco-2026-12-30.csv)

## 总体

| 指标 | 覆盖/总数 | 比例 |
|---|---:|---:|
| 行（LINE） | 1783 / 1949 | **91.48%** |
| 分支（BRANCH） | 474 / 687 | **69.00%** |

## 核心业务 Service 行覆盖率

| 类 | 行覆盖 | 比例 |
|---|---:|---:|
| `UserService` | 62 / 67 | 92.5% |
| `AuthService` | 34 / 37 | 91.9% |
| `AnnouncementService` | 89 / 93 | 95.7% |
| `ItemServiceImpl` | 230 / 260 | 88.5% |
| `ReviewServiceImpl` | 97 / 100 | 97.0% |
| `OrderServiceImpl` | 129 / 155 | 83.2% |
| `OrderQueryServiceImpl` | 25 / 25 | 100% |
| `OrderMetricsProvider` | 36 / 36 | 100% |
| `ChatServiceImpl` | 143 / 156 | 91.7% |
| `MembershipServiceImpl` | 76 / 81 | 93.8% |
| `MockPaymentServiceImpl` | 40 / 44 | 90.9% |
| `AnalyticsServiceImpl` | 40 / 41 | 97.6% |
| `JwtTokenService` | 30 / 31 | 96.8% |

说明：`ItemImageStorageService`（文件存储辅助类）为 6/28（21.4%），属于存储工具而非核心业务 Service，未达到核心业务 50% 的同类口径；其上传路径已有 QA-01 真实浏览器覆盖。核心业务 Service 均高于 50%。

完整类级数据见 CSV；HTML 报告由 `mvn verify` 生成在 `backend/target/site/jacoco/index.html`（构建产物不提交）。
