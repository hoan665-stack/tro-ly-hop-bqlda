package vn.banqlda.trolyhop.asr

/** Lời gọi thẳng vào thư viện TinyASR (libtinyasr_jni.so). Chỉ gọi trên luồng ASR. */
object TinyAsr {
    init { System.loadLibrary("tinyasr_jni") }

    @JvmStatic external fun pinBigCores(): Int
    @JvmStatic external fun load(asrPath: String, vadPath: String, threads: Int): Long
    @JvmStatic external fun free(models: Long)

    @JvmStatic external fun sessionNew(models: Long, lang: String, beam: Int): Long
    @JvmStatic external fun sessionContext(session: Long, title: String, description: String)
    @JvmStatic external fun sessionPush(session: Long, pcm: FloatArray, n: Int): String?
    @JvmStatic external fun sessionFinish(session: Long): String?
    @JvmStatic external fun sessionFree(session: Long)

    @JvmStatic external fun fileNew(models: Long, lang: String, beam: Int): Long
    @JvmStatic external fun fileContext(file: Long, title: String, description: String)
    @JvmStatic external fun filePush(file: Long, pcm: FloatArray, n: Int)
    @JvmStatic external fun fileFinish(file: Long)
    @JvmStatic external fun fileNext(file: Long): String?
    @JvmStatic external fun fileProgress(file: Long): Float
    @JvmStatic external fun fileFree(file: Long)
}
