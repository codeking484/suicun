# 穗存 · 离线记账与存钱

一个简洁的中文 Android 个人账本。数据保存在手机本地，无账号、无广告、不申请网络权限。

![穗存界面预览](docs/ui-preview.png)

界面预览使用自动化测试中的示例数据，正式安装后的账本为空。

## 下载安装

进入 [Releases](https://github.com/codeking484/suicun/releases)，打开需要的版本，在 Assets 中下载对应的 APK。每个正式版本单独保留安装包、更新说明和 SHA-256 校验文件；GitHub 自动生成的 Source code 压缩包是源码，不能直接安装。

仓库目前为私有，下载时需要登录有仓库访问权限的 GitHub 账号。应用要求 Android 8.0 及以上；升级时使用同一签名的更高版本 APK 覆盖安装，建议先在应用内导出备份。

## 已实现功能

- **日常记账**：收入、支出、账户间转账；金额支持加减乘除、括号；日期、备注、编辑和删除。
- **账目明细**：按月或全部日期浏览，按类型、账户筛选，搜索备注、分类、账户与金额。
- **账户管理**：现金、银行卡、电子钱包、信用卡、其他账户；初始余额、自动余额、资产负债、归档与恢复。
- **自定义分类**：内置 12 个支出分类与 6 个收入分类；自定义名称、图标、颜色，支持归档。
- **存钱目标**：多个目标、目标金额、可选期限、进度与日均计划；存入、取出、修改和删除存取记录。
- **预算**：每月总预算与分类预算、剩余额度与超支显示、沿用上月设置。
- **定期记账**：每月固定收支、短月月末处理、暂停/恢复；每次打开应用时补记到期账单。
- **统计**：月度收支、结余、日均支出、环比、结余率、近半年趋势、分类占比、年度汇总。
- **备份**：完整 JSON 备份、可选密码加密、校验后恢复、恢复前自动快照、撤销上次恢复。
- **导出**：UTF-8 BOM CSV 流水，可在 Excel 中查看；包含公式注入防护和标准 CSV 转义。
- **外观与隐私**：浅色、深色、跟随系统；金额隐藏；可选系统指纹/面容/锁屏密码验证，应用锁开启时阻止截图。

## 数据与计算规则

1. 仅使用人民币，金额以 Long 整数分保存，计算器使用 BigDecimal，最终结果四舍五入到分。
2. 初始余额不会计入收入。账户余额 = 初始余额 + 收入 − 支出 + 转入 − 转出。信用卡欠款以负数表示。
3. 转账不计入收入、支出、预算消耗或结余率；不会增加净资产。
4. 存钱目标只记录储蓄进度，不改变实际账户余额，也不重复计入资产。实际账户划转请另记转账。
5. 总预算与分类预算相互独立；分类预算不会自动汇总成总预算。
6. 定期记账只在打开/回到应用时执行，不是后台支付、不触发真实扣款、不发送后台通知。暂停期间的账单在恢复时不会补记。
7. 当前月环比比较“本月至今”与“上月整月”，页面会明确说明。

## 隐私与备份

- 主清单不声明 INTERNET 权限，没有账号服务器、广告或分析 SDK。
- Room 数据库位于应用私有目录，禁用系统云备份及设备转移备份。数据库本身未采用 SQLCipher 加密。
- 应用锁调用 Android 系统验证，不存储指纹或锁屏密码。请先在系统中设置设备锁。
- 加密备份采用 AES-256-GCM，随机盐/随机 nonce，PBKDF2-HMAC-SHA256（210,000 次）派生密钥。备份密码无法找回。
- 恢复前校验版本、编号、金额、日期、引用关系和目标余额，通过 Room 事务整体替换；失败时保留当前账本。
- 恢复前快照保存在应用私有目录，仅保留最近一次；撤销会丢弃该次恢复之后的修改。
- 卸载、清除数据或丢失手机可能导致账本丢失。请定期手动导出备份，并另存于安全位置。
- 系统文件选择器可能提供云盘位置；这是系统提供者的能力，穗存本身不联网。
- 单条金额上限为 999,999,999.99 元，备份文件上限 20 MB，每张表的导入记录上限 100,000。

## 构建

- Android 8.0（API 26）及以上，compile/target SDK 35。
- JDK 17、Gradle 8.11.1、Android Gradle Plugin 8.9.2、Kotlin 2.1.20、Jetpack Compose、Room。
- 可用 Android Studio 打开项目根目录。首次构建需要网络下载开发依赖，安装后的 App 不需要网络。

Windows 快捷构建：

~~~powershell
.\build.ps1              # 调试安装包
.\build.ps1 -Test        # 运行逻辑、数据库和 Compose 界面测试
.\build.ps1 -Release     # 使用本机签名配置生成 release 安装包
~~~

也可以双击 build.bat。toolchain.local.json 为当前电脑配置本地工具位置，不进入源码分发包；换电脑请安装 Android Studio/JDK 并配置 JAVA_HOME 和 local.properties。

常规 Gradle 命令：

~~~powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
.\gradlew.bat :app:assembleRelease
~~~

默认 app/build/outputs/apk/ 为安装包目录；app/build/reports/tests/ 为测试报告；app/build/screenshots/ 为自动化界面测试截图。截图中的示例流水只存在于测试目录，不会预装进用户账本。

Windows 上如果中文项目路径导致测试工具兼容问题，可在 local.properties 中设置 suicun.buildRoot，指定一个不含中文的构建目录；构建产物会写入该目录下的 app/ 子目录。此配置仅用于本机，不进入版本控制。

## 发布签名

签名文件应保存在 signing/release.jks（别名 suicun），配置在 signing.properties，使用 storePassword 和 keyPassword 两个属性；两者均被 .gitignore 排除。请另行妥善备份，勿提交到 GitHub。后续升级必须使用相同签名，丢失签名可能无法覆盖安装。其他开发者可直接构建 debug 版，或配置自己的 release 签名。

## 发布每个版本

使用本地脚本发布，不需要把签名私钥上传到 GitHub。脚本默认执行单元测试、Release 构建和 Lint，检查 APK 签名、包名、版本及网络权限，再建立对应版本的 Release，上传 APK 和校验文件；所有附件验证完成后才发布该 Release。

1. 在 app/build.gradle.kts 中更新 versionName，并递增 versionCode。
2. 在 release-notes/ 中新增同版本的 Markdown 更新说明，例如 1.0.1.md。
3. 提交并推送源码，确保本地工作区干净且当前提交已推送到 origin。
4. 在配好 JDK 17、Android SDK 和原始签名的 Windows 电脑上运行：

~~~powershell
.\publish-release.ps1
~~~

GitHub 登录使用 Git Credential Manager（随 Git for Windows 安装）。首次登录可执行 git credential-manager github login --browser。脚本默认从 origin 读取 GitHub 仓库地址，凭据只在当前进程内使用，不写入项目文件。

发布名称为 Suicun v版本号，标签为 v版本号，附件为 Suicun-版本号.apk 和 SHA256SUMS.txt。旧版本不会被删除或覆盖；同版本已发布时脚本会停止。发布中断后可以重新运行，继续该版本的草稿。已发布版本需要修正时应递增版本号。

对已经完成测试的现有安装包，可以显式提供路径：

~~~powershell
.\publish-release.ps1 -ApkPath '安装包\穗存-1.0.0.apk'
~~~

指定 ApkPath 会跳过重新构建和测试，但仍检查 APK 签名、包名、版本、非调试配置与权限。添加 -ValidateOnly 可只做本地验证，不发布。临时附件位于 .release/，不会提交到 Git。

## 代码结构

~~~text
app/src/main/java/cn/suicun/money/
  data/       Room 实体、DAO、事务仓库、备份与 CSV
  domain/     金额解析与格式化
  ui/         主题、公共组件、页面、编辑表单和导航
  MainActivity.kt      系统窗口与应用锁
  LedgerViewModel.kt   页面状态和文件操作
app/src/test/          金额、数据库、备份、界面交互测试
app/schemas/           Room 数据库 schema
~~~

数据库升级必须添加显式 Migration 并更新 schema，不使用破坏式迁移。正式手机上的指纹、人脸、厂商文件选择器和系统导航行为仍需在相应设备上验收。
