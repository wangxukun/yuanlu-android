# 远路播客 Android

代码核对：2026-11-17。Kotlin / Compose / Hilt / Retrofit / Media3 单 app 模块；后端共用 [yuanlu](../yuanlu/README.md)。完整导航与模块位置见 [ANDROID.md](ANDROID.md)。

## 构建

JDK 17，compile/target SDK 36，min SDK 24；具体依赖版本见 gradle/libs.versions.toml。Gradle 配置见 app/build.gradle.kts，不能沿用原计划中的版本草案。

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
# 连接测试设备后：
.\gradlew.bat :app:connectedDebugAndroidTest
```

debug 默认 http://10.0.2.2:3000/；真机用 local.properties 的 debug.baseUrl 覆盖。release 默认 https://www.wxkzd.com/，release.baseUrl 可覆盖；Retrofit 地址保留末尾 `/`。

release 签名读取 local.properties：release.storeFile / storePassword / keyAlias / keyPassword（均带 release. 前缀）。未配置 storeFile 时产出未签名 release；本地凭据与 keystore 不入库。备案指纹记录见 [docs/BEIAN.md](docs/BEIAN.md)，使用前从当前签名证书复核。

## 文档导航

- [ANDROID.md](ANDROID.md)：现有能力、数据流、代码入口与组件约定。
- [UI-TASK.md](UI-TASK.md)：保留的 UI 整理候选与未实现能力，不能当作当前缺陷数量或验收结论。
- 单元测试在 app/src/test/；Compose 设备测试在 app/src/androidTest/。本轮仅修文档，不以旧“17/23 项全绿”证明当前版本通过。
