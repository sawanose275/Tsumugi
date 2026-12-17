package android.app

import android.content.Context
import android.content.ContextWrapper
import java.io.File

open class Application(
    baseDataDir: File = defaultTsumugiDataDir(),
    pkgName: String = "com.tsumugi.app"
) : ContextWrapper(Context(baseDataDir, pkgName)) {
    override val applicationContext: Context get() = this
}
