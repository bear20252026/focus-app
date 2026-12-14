# 系统分享触发证据（分享 sheet「共享」按钮）

## 1. 代码位置（`app/src/main/java/com/focus/app/ui/screens/ActivityExtras.kt`）

| 环节 | 行号 | 说明 |
| --- | --- | --- |
| 点击回调 | 176–185 | 「共享」胶囊按钮：先导出 PNG 到 MediaStore 拿 content URI，再组装分享规格并拉起系统分享 |
| 纯规格数据类 | 424–431 | `ShareSpec(action, mimeType, stream, text)`，与 Android 解耦，便于单测 |
| 规格构造 | 434–435 | `buildShareSpec(text, imageUri)`：`ACTION_SEND` + `image/png` |
| Intent 组装 / 拉起 | 438–453 | `launchShare()`：`Intent(action)`、`type`、`EXTRA_STREAM`(图片 URI)、`EXTRA_TEXT`(文案)、`resolveActivity` 探测、`createChooser` |
| PNG 导出 | 457–491 | `renderShareImage()`：Canvas 手绘分享卡 Bitmap（数字全部来自 core 汇总） |
| MediaStore 持久化 | 494–507 | `persistShareImage()`：写入 `MediaStore.Images.Media.EXTERNAL_CONTENT_URI`，返回 content URI |

### 实际 Intent 组装代码（摘录）

```kotlin
private fun launchShare(ctx: Context, spec: ShareSpec) {
    val intent = Intent(spec.action).apply {
        type = spec.mimeType
        spec.stream?.let { putExtra(Intent.EXTRA_STREAM, Uri.parse(it)) }
        putExtra(Intent.EXTRA_TEXT, spec.text)
    }
    Log.i("ActivityShare", "share intent action=${intent.action} type=${intent.type} stream=${spec.stream}")
    val resolved = runCatching { intent.resolveActivity(ctx.packageManager) }.getOrNull()
    if (resolved != null) {
        ctx.startActivity(Intent.createChooser(intent, ctx.getString(R.string.act_share_title)))
    } else {
        Log.w("ActivityShare", "no activity resolved for share intent")
    }
}
```

- `action` = `Intent.ACTION_SEND`（`android.intent.action.SEND`）
- `type` = `image/png`
- `EXTRA_STREAM` = MediaStore content URI（`content://media/...`），无图时为 null
- `EXTRA_TEXT` = 当日汇总文案（`act_share_summary`）
- 不是 toast；真实拉起 `startActivity(Intent.createChooser(...))`。

## 2. 单元测试断言（`app/src/test/java/com/focus/app/core/ActivityExtrasTest.kt`）

无设备 / 无模拟器环境，按任务约定用单测断言 Intent 规格的 action / type / extra 正确：

```kotlin
/** 分享意图规格：ACTION_SEND + image/png + EXTRA_STREAM URI + 文案；无图时 stream 为 null。 */
@Test
fun shareSpecIsActionSendWithImagePngAndStream() {
    val spec = buildShareSpec("hello", "content://media/external/images/media/1")
    assertEquals(Intent.ACTION_SEND, spec.action)
    assertEquals("image/png", spec.mimeType)
    assertEquals("content://media/external/images/media/1", spec.stream)
    assertEquals("hello", spec.text)

    val noImage = buildShareSpec("hello", null)
    assertEquals(Intent.ACTION_SEND, noImage.action)
    assertEquals("image/png", noImage.mimeType)
    assertNull(noImage.stream)
    assertEquals("hello", noImage.text)
}
```

测试结果（`app/build/test-results/testDebugUnitTest/TEST-com.focus.app.core.ActivityExtrasTest.xml`）：

- `shareSpecIsActionSendWithImagePngAndStream` ✅ 通过
- `monthExtrasCountSessionsAndActiveDaysFromRecords` ✅ 通过
- 该文件 5 个用例全部通过；全量 `testDebugUnitTest` 52 个用例，0 failures / 0 errors。

## 3. 待设备 / CI 补验项

- `resolveActivity` 非空分支与 `createChooser` 实际弹窗：需在有设备或模拟器的环境跑一次，日志 tag `ActivityShare`，打印 `action/type/stream`。
- 当前构建栈 Compose layer 快照 API 不可用（`rememberGraphicsLayer` / `toBitmap` 在本栈产物中不存在），导出图为 Canvas 手绘汇总卡；待线 2 的 CI 出图流水线就绪后，可改为对当前卡片图层截图再入 MediaStore。
- 未声明 FileProvider：图片走 MediaStore `EXTERNAL_CONTENT_URI` 导出（任务允许的两条路径之一），无需改动 Manifest。
