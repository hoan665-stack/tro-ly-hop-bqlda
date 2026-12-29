package vn.banqlda.trolyhop.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import vn.banqlda.trolyhop.R

object Mau {
    val Thep = Color(0xFF17324A)      // xanh thép: màu chủ đạo
    val ThepDem = Color(0xFF10283B)   // nền màn ghi âm
    val ThepNhat = Color(0xFF183A54)
    val VienToi = Color(0xFF3D5A72)
    val Vang = Color(0xFFF2B705)      // vàng mũ bảo hộ: điểm nhấn
    val VangNhat = Color(0xFFFBEBB5)
    val Do = Color(0xFFB3261E)        // quá hạn, đang ghi
    val DoSang = Color(0xFFFF5A4E)
    val Nen = Color(0xFFF3F4F1)
    val Giay = Color(0xFFFFFFFF)
    val Muc = Color(0xFF15202B)
    val MucPhu = Color(0xFF55606A)
    val Vien = Color(0xFFDDE0DA)
    val VienDam = Color(0xFFC9CEC8)
    val XanhLa = Color(0xFF1D5E3A)
    val XanhLaNhat = Color(0xFFDDEFE3)
    val ChuSang = Color(0xFFB9C7D3)
}

val BeVietnam = FontFamily(
    Font(R.font.bevietnampro_light, FontWeight.Light),
    Font(R.font.bevietnampro_regular, FontWeight.Normal),
    Font(R.font.bevietnampro_medium, FontWeight.Medium),
    Font(R.font.bevietnampro_semibold, FontWeight.SemiBold),
    Font(R.font.bevietnampro_bold, FontWeight.Bold),
    Font(R.font.bevietnampro_extrabold, FontWeight.ExtraBold),
)

private val base = TextStyle(fontFamily = BeVietnam, color = Mau.Muc)

private val typo = Typography(
    displayLarge = base.copy(fontSize = 72.sp, fontWeight = FontWeight.Light, letterSpacing = (-2).sp),
    headlineLarge = base.copy(fontSize = 32.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
    titleLarge = base.copy(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
    titleMedium = base.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold),
    titleSmall = base.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = base.copy(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = base.copy(fontSize = 15.sp, lineHeight = 23.sp),
    bodySmall = base.copy(fontSize = 13.sp, lineHeight = 18.sp, color = Mau.MucPhu),
    labelLarge = base.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = base.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = base.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
)

@Composable
fun TroLyHopTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Mau.Thep, onPrimary = Color.White, secondary = Mau.Vang, onSecondary = Mau.Muc,
            background = Mau.Nen, onBackground = Mau.Muc, surface = Mau.Giay, onSurface = Mau.Muc, error = Mau.Do,
            outline = Mau.VienDam,
        ),
        typography = typo,
        content = content,
    )
}

/** Chữ kiểu Times New Roman (Tinos) cho tờ biên bản. */
val TimesLike = FontFamily(
    Font(R.font.tinos_regular, FontWeight.Normal),
    Font(R.font.tinos_bold, FontWeight.Bold),
    Font(R.font.tinos_italic, FontWeight.Normal, androidx.compose.ui.text.font.FontStyle.Italic),
    Font(R.font.tinos_bolditalic, FontWeight.Bold, androidx.compose.ui.text.font.FontStyle.Italic),
)
