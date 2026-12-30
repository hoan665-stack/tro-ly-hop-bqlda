package vn.banqlda.trolyhop.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Cài đặt của đơn vị: thông tin đầu văn bản, người chủ trì, thư ký, khóa Gemini API (mã hóa bằng kho khóa của máy). */
class AppSettings(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("cai-dat", Context.MODE_PRIVATE)

    var coQuanChuQuan: String get() = p.getString("cqcq", "") ?: ""; set(v) = p.edit().putString("cqcq", v).apply()
    var tenBan: String get() = p.getString("ban", "") ?: ""; set(v) = p.edit().putString("ban", v).apply()
    var kyHieu: String get() = p.getString("kyhieu", "BB") ?: ""; set(v) = p.edit().putString("kyhieu", v).apply()
    var diaDiem: String get() = p.getString("diadiem", "") ?: ""; set(v) = p.edit().putString("diadiem", v).apply()
    var chuTri: String get() = p.getString("chutri", "") ?: ""; set(v) = p.edit().putString("chutri", v).apply()
    var chuTriChucVu: String get() = p.getString("chutri_cv", "") ?: ""; set(v) = p.edit().putString("chutri_cv", v).apply()
    var thuKy: String get() = p.getString("thuky", "") ?: ""; set(v) = p.edit().putString("thuky", v).apply()
    var thuKyChucVu: String get() = p.getString("thuky_cv", "") ?: ""; set(v) = p.edit().putString("thuky_cv", v).apply()
    var noiNhan: String get() = p.getString("noinhan", "Các thành phần dự họp;\nLưu: VT, Hồ sơ.") ?: ""; set(v) = p.edit().putString("noinhan", v).apply()

    /** Thành phần tham dự thường lệ, mỗi dòng một đơn vị hoặc người: đưa vào biên bản khi cuộc họp không giới thiệu đủ. */
    var thanhPhan: String get() = p.getString("thanhphan", "") ?: ""; set(v) = p.edit().putString("thanhphan", v).apply()
    fun thanhPhanList() = thanhPhan.lines().map { it.trim().removePrefix("-").removePrefix("•").trim().trimEnd('.') }.filter { it.isNotEmpty() }
    /** Các loại họp hiện ở trang chủ, mỗi dòng một loại. */
    var loaiHop: String get() = p.getString("loaihop", LOAI_HOP_MAC_DINH) ?: LOAI_HOP_MAC_DINH; set(v) = p.edit().putString("loaihop", v).apply()
    fun loaiHopList() = loaiHop.lines().map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { LOAI_HOP_MAC_DINH.lines() }
    /** Bật thì không gửi gì cho Gemini: chỉ ghi âm, chép lời trên máy, lập biên bản trống để tự điền. */
    var khongGuiRaNgoai: Boolean get() = p.getBoolean("khong_gui", false); set(v) = p.edit().putBoolean("khong_gui", v).apply()

    var model: String get() = p.getString("model", "gemini-2.5-flash") ?: "gemini-2.5-flash"; set(v) = p.edit().putString("model", v.trim()).apply()

    var apiKey: String
        get() = p.getString("khoa", null)?.let { runCatching { SecretBox.decrypt(it) }.getOrNull() } ?: ""
        set(v) = p.edit().putString("khoa", if (v.isBlank()) null else SecretBox.encrypt(v.trim())).apply()
    val hasKey get() = p.contains("khoa")
}

private object SecretBox {
    private const val ALIAS = "trolyhop_gemini_api"
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return g.generateKey()
    }
    fun encrypt(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key())
        return b64(c.iv) + ":" + b64(c.doFinal(s.toByteArray()))
    }
    fun decrypt(s: String): String {
        val (iv, data) = s.split(":")
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, d64(iv)))
        return String(c.doFinal(d64(data)))
    }
    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun d64(s: String) = Base64.decode(s, Base64.NO_WRAP)
}

const val LOAI_HOP_MAC_DINH = "Họp giao ban\nHọp chuyên đề\nHọp xử lý công việc\nHội nghị\nHọp hội đồng\nHọp khác"
