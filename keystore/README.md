# Keystore（仅调试用途）

本目录的 `focus-debug.jks` 是 **debug 构建固定签名**，用于保证：

- 本地安装与 CI 产出的 debug APK 签名一致，覆盖安装无需卸载；
- 跨 CI run 对比证书 SHA-256 可复现；
- 真机反馈时可校验安装包是否为本工程构建。

## 凭据

| 项 | 值 |
|---|---|
| 别名（alias） | `focus-debug` |
| 密钥算法 | RSA 2048，`SHA256withRSA` |
| 有效期 | 36500 天（约 100 年） |
| storepass / keypass | `focusdebug2026` |
| 主体（dname） | `CN=Focus Debug,O=Focus,C=CN` |
| 类型 | PKCS12（`.jks`） |

密码明文入库是**调试 keystore** 的通行约定：它只签 debug 包，不保护任何生产资产。

## 红线

- **禁止**把本 keystore 用于 release 构建；release 签名配置维持原状（不在这里配置）。
- 不要把本目录的私钥内容复制到任何外部仓库 / 聊天记录；它仅供本工程 CI 与本地复现使用。
- 若后续发布正式版，应另行生成 release keystore，并通过 CI Secrets 注入，不入库。

## 校验证书指纹

```bash
keytool -list -v -keystore keystore/focus-debug.jks -storepass focusdebug2026 | grep SHA256
```

APK 证书指纹：

```bash
keytool -printcert -jarfile app/build/outputs/apk/debug/app-debug.apk | grep -A1 SHA256
```
