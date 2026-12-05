package com.andaxin.feature.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Type
import com.andaxin.feature.brief.ScaffoldPage
import com.andaxin.shell.Sheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val LICENSE_ASSET = "licenses/GPL-3.0.txt"
private const val NOTICES_ASSET = "licenses/THIRD_PARTY.md"
private const val MELOX_NOTICE_ASSET = "licenses/melox-adaptations.txt"
private const val MELOX_LICENSE_ASSET = "licenses/melox-GPL-3.0.txt"
private const val APACHE_LICENSE_ASSET = "licenses/miuix-Apache-2.0.txt"
private const val COUI_LICENSE_ASSET = "licenses/coui-Apache-2.0.txt"
private const val SOFTGLASS_LICENSE_ASSET = "licenses/softglass-Apache-2.0.txt"
private const val SYSTEM_UI_NOTICES_ASSET = "licenses/system-ui-notices.txt"

@Composable
fun LicenseScreen(onBack: () -> Unit) {
    val ink = LocalInk.current
    val context = LocalContext.current
    val assets = listOf(LICENSE_ASSET, NOTICES_ASSET, MELOX_NOTICE_ASSET, MELOX_LICENSE_ASSET, APACHE_LICENSE_ASSET, COUI_LICENSE_ASSET, SOFTGLASS_LICENSE_ASSET, SYSTEM_UI_NOTICES_ASSET)
    var texts by remember { mutableStateOf<Map<String, Result<String>>>(emptyMap()) }
    LaunchedEffect(context) {
        texts = withContext(Dispatchers.IO) {
            assets.associateWith { path -> runCatching { readAsset(context, path).also { require(it.isNotBlank()) { "Empty asset: $path" } } } }
        }
    }

    ScaffoldPage(title = "开源许可", onBack = onBack) {
        // 第一节：GPLv3 §5(d) 点名的四样东西，不折叠、不放在全文后面
        Sheet {
            Text(
                "安大信·随身听 (andaxin-walkman)",
                fontSize = Type.body,
                fontWeight = FontWeight.SemiBold,
                color = ink.strong,
            )
            Spacer(Modifier.height(Gap.xxs))
            Text("Copyright 2026 linjianwuovo", fontSize = Type.meta, color = ink.body)
            Spacer(Modifier.height(Gap.sm))
            Text(
                "本程序是自由软件：你可以依 GNU 通用公共许可协议第 3 版（GNU GPL v3）的条款" +
                    "再分发和/或修改它。",
                fontSize = Type.meta,
                lineHeight = Type.metaLine,
                color = ink.body,
            )
            Spacer(Modifier.height(Gap.xs))
            Text(
                "本程序不带任何担保，连「可商用」和「适合某个特定用途」这两条默示担保也没有。" +
                    "许可全文在本屏下方，也可以从仓库根的 LICENSE 取（github.com/linjianwuovo/andaxin-walkman）。",
                fontSize = Type.meta,
                lineHeight = Type.metaLine,
                color = ink.muted,
            )
            Spacer(Modifier.height(Gap.xs))
            Text(
                "本应用的第三方和上游来源列于下方；播放器界面的部分布局与交互改编自 Melox，" +
                    "对应修改说明和完整许可副本可在本页查看。",
                fontSize = Type.micro,
                lineHeight = Type.microLine,
                color = ink.muted,
            )
        }

        Spacer(Modifier.height(Gap.lg))

        Sheet {
            SectionHeading("Melox 界面改编 · GPL-3.0-only")
            Spacer(Modifier.height(Gap.xs))
            Text(
                "音乐界面的部分布局与交互改编自 Inefy-03/Melox 及其贡献者，而非小米系统源码。" +
                    "上游：https://github.com/Inefy-03/Melox，提交 ecd04c5e8d77993071263a38b4cee5b5ddcec8ba。" +
                    "安大信改为使用现有业务数据与操作；未采用上游品牌、图像、图标或字体。" +
                    "本改编按 GPL 第 3 版提供，不带任何担保；以下为完整修改说明和许可副本。",
                fontSize = Type.micro, lineHeight = Type.microLine, color = ink.body,
            )
            Spacer(Modifier.height(Gap.sm))
            LicenseAsset(texts[MELOX_NOTICE_ASSET], "Melox 修改与来源说明")
            Spacer(Modifier.height(Gap.sm))
            SectionHeading("Melox · GNU GPL 第 3 版全文")
            LicenseAsset(texts[MELOX_LICENSE_ASSET], "Melox GPL 全文")
        }
        Spacer(Modifier.height(Gap.lg))
        Sheet {
            SectionHeading("Miuix · Apache License 2.0")
            Spacer(Modifier.height(Gap.xs))
            Text(
                "官方组件 Miuix 0.9.5-beta04，compose-miuix-ui/miuix 及其贡献者。" +
                    "上游：https://github.com/compose-miuix-ui/miuix，提交 3c560868758f80cd97bbdab2f8e53612ad1c56be。" +
                    "本项目调用公开 API；构建时对 Miuix 的 MCU6 引用及私有 namespace 做了 ABI 隔离重写，具体修改和实际版权见下方清单。冻结上游全树无 NOTICE。",
                fontSize = Type.micro, lineHeight = Type.microLine, color = ink.body,
            )
            Spacer(Modifier.height(Gap.sm))
            SectionHeading("Apache License 2.0 全文")
            LicenseAsset(texts[APACHE_LICENSE_ASSET], "Apache 2.0 全文")
        }
        Spacer(Modifier.height(Gap.lg))

        Sheet {
            SectionHeading("COUI / SoftGlass 来源与许可")
            Spacer(Modifier.height(Gap.xs))
            LicenseAsset(texts[SYSTEM_UI_NOTICES_ASSET], "系统 UI 组件来源与归属说明")
            Spacer(Modifier.height(Gap.sm))
            SectionHeading("COUI 2.1.0 · Apache License 2.0 全文")
            LicenseAsset(texts[COUI_LICENSE_ASSET], "COUI Apache 2.0 全文")
            Spacer(Modifier.height(Gap.sm))
            SectionHeading("SoftGlass 0.1.4 · Apache License 2.0 全文")
            LicenseAsset(texts[SOFTGLASS_LICENSE_ASSET], "SoftGlass Apache 2.0 全文")
        }
        Spacer(Modifier.height(Gap.lg))

        // 第二节：第三方清单。同样放 assets，跟仓库根 NOTICE 的内容对齐
        Sheet {
            SectionHeading("第三方组件")
            Spacer(Modifier.height(Gap.xs))
            Text("0.9.67 的对应源码 ZIP、APK、verification.json 与 SHA-256随本次 GitHub Release 一并发布。请按 verification.json 核对修订及 SHA-256；构建步骤见 docs/BUILDING-ANDROID-0.9.67.md。公开 v0.9.64 不是本集成版的对应源码。", fontSize = Type.micro, lineHeight = Type.microLine, color = ink.muted)
            Spacer(Modifier.height(Gap.xs))
            Text(
                "以下清单已附固定组件来源、实际版权、许可全文及 MCU5/私有 MCU6 的隔离修改声明；5.0.1 与 6.0.0 的确切原文已分别保留；对应源码及核验记录随本次发布一并交付。趣智校园保留原作者与使用限制，侵权通知可按平台流程下架。" +
                    "仓里还有几样不是本项目的东西（网易云音乐的专有运行时、SF Pro 与 MiSans 字体、" +
                    "PV Tool 的模板），它们不在 GPLv3 的授权范围内，NOTICE 第七节列了清单。",
                fontSize = Type.micro,
                lineHeight = Type.microLine,
                color = ink.muted,
            )
            Spacer(Modifier.height(Gap.sm))
            LicenseAsset(texts[NOTICES_ASSET], "第三方组件清单")
        }

        Spacer(Modifier.height(Gap.lg))

        // 第三节：许可全文。放在最后 —— 前面两节是"一眼要看到的"，这一节是"要的时候能查到"
        Sheet {
            SectionHeading("GNU GENERAL PUBLIC LICENSE 第 3 版")
            Spacer(Modifier.height(Gap.xs))
            Text(
                "以下是许可原文，未改动一个字。长按可以选中复制。",
                fontSize = Type.micro,
                lineHeight = Type.microLine,
                color = ink.muted,
            )
            Spacer(Modifier.height(Gap.sm))
            LicenseAsset(texts[LICENSE_ASSET], "许可全文")
        }
    }
}

@Composable
private fun LicenseAsset(result: Result<String>?, what: String) {
    AssetText(result?.getOrNull(), result?.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }, what)
}

/** 小节标题：跟关于页其它卡里的小标题同一档字重，不另造样式。 */
@Composable
private fun SectionHeading(text: String) {
    Text(text, fontSize = Type.title, fontWeight = FontWeight.SemiBold, color = LocalInk.current.strong)
}

/**
 * 一段从 assets 读来的长文本。
 *
 * 三态必须分清楚：还在读、读失败、读到了。前两态都要在屏上留下字，
 * 否则用户看到的就是一张空白卡 —— 那比报错更糟，它看起来像"这版没有许可"。
 * 等宽字体是给许可原文用的：原文的缩进和条款编号靠空格对齐，换了比例字体就散了。
 */
@Composable
private fun AssetText(body: String?, error: String?, what: String) {
    val ink = LocalInk.current
    when {
        error != null -> Text(
            "读不到$what（$error）。这不是「没有」，是这一版打包漏了 assets/licenses/ 下的文件。",
            fontSize = Type.micro,
            lineHeight = Type.microLine,
            color = ink.muted,
        )
        body == null -> Text("正在读取$what…", fontSize = Type.micro, color = ink.faint)
        else -> SelectionContainer {
            Text(
                text = body,
                fontSize = Type.tiny,
                lineHeight = Type.tinyLine,
                fontFamily = FontFamily.Monospace,
                color = ink.body,
                modifier = Modifier.fillMaxWidth().padding(top = Gap.xxs),
            )
        }
    }
}

/** 读 assets 里的一份 UTF-8 文本。路径错了、文件没打进包，都会在这里抛出来，由调用方如实显示。 */
private fun readAsset(context: android.content.Context, path: String): String =
    context.assets.open(path).use { it.readBytes().toString(Charsets.UTF_8) }
