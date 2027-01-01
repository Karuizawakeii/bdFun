package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.R
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 头像角标类型，优先级与 PiliPlus 的 PendantAvatar 一致：认证优先于大会员。 */
private enum class AvatarBadgeKind { None, Vip, Person, Institution }

private fun avatarBadgeKind(vipStatus: Int, officialType: Int): AvatarBadgeKind = when {
    officialType == 0 -> AvatarBadgeKind.Person
    officialType == 1 -> AvatarBadgeKind.Institution
    officialType < 0 && vipStatus > 0 -> AvatarBadgeKind.Vip
    else -> AvatarBadgeKind.None
}

/**
 * 通用头像：头像本体 + 头像框（挂件）+ 右下角认证/大会员角标。
 *
 * 几何与 PiliPlus 的 PendantAvatar 一致：有头像框时头像缩小 [pendantOffset]（默认 6dp），
 * 头像框按缩小后头像的 1.75 倍居中绘制，可以超出 [size] 占位框；
 * 角标贴在 [size] 占位框右下角，默认尺寸为 [size] / 3。
 * 头像框受「显示装扮」总开关控制，认证/大会员角标与 PiliPlus 一样独立显示。
 */
@Composable
internal fun PendantAvatar(
    url: String,
    size: Dp,
    modifier: Modifier = Modifier,
    pendantUrl: String = "",
    pendantName: String = "",
    pendantOffset: Dp = 6.dp,
    badgeSize: Dp = size / 3f,
    vipStatus: Int = 0,
    officialType: Int = -1,
    contentScale: ContentScale = ContentScale.Crop,
    showPendant: Boolean = LocalSettingsBindings.current.showDecoration,
    onClick: (() -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    val frame = pendantUrl.takeIf { showPendant && it.isNotBlank() }
    val innerSize = if (frame != null) size - pendantOffset else size
    val badge = avatarBadgeKind(vipStatus, officialType)
    Box(
        modifier = modifier
            .size(size)
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = null, indication = null, onClick = onClick)
                } else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = rememberImageRequest(url),
            contentDescription = null,
            contentScale = contentScale,
            modifier = Modifier
                .size(innerSize)
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh),
        )
        if (frame != null) {
            // 用 requiredSize 才能画出 size 占位框外；调用方所在容器要留出顶部/左右余量。
            AsyncImage(
                model = rememberImageRequest(frame),
                contentDescription = pendantName.takeIf { it.isNotBlank() }?.let { "$it 头像框" } ?: "头像框",
                contentScale = ContentScale.Fit,
                modifier = Modifier.requiredSize(innerSize * 1.75f),
            )
        }
        if (badge != AvatarBadgeKind.None) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(badgeSize)
                    .clip(CircleShape)
                    .background(colors.surface),
                contentAlignment = Alignment.Center,
            ) {
                when (badge) {
                    AvatarBadgeKind.Vip -> Image(
                        painter = painterResource(R.drawable.ic_badge_vip),
                        contentDescription = "大会员",
                        modifier = Modifier.fillMaxSize(),
                    )
                    AvatarBadgeKind.Person, AvatarBadgeKind.Institution -> {
                        val tint = if (badge == AvatarBadgeKind.Person) {
                            Color(0xFFFFCC00)
                        } else {
                            Color(0xFF40C4FF)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(tint),
                            contentAlignment = Alignment.Center,
                        ) {
                            // PiliPlus 的 offline_bolt 是「实心圆 + 镂空闪电」：
                            // 这里用主题 surface 色的闪电盖在实心圆上，效果等价。
                            AppGlyph(
                                teakIcons.drawables.ZapFilled,
                                colors.surface,
                                size = badgeSize * 0.72f,
                                contentDescription = if (badge == AvatarBadgeKind.Person) "认证个人" else "认证机构",
                            )
                        }
                    }
                    AvatarBadgeKind.None -> Unit
                }
            }
        }
    }
}
