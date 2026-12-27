package io.github.proify.lyricon.mgaprovider

import android.app.Application
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * 按结构定位播放对象并监听其构造，避免主动触发宿主的 lazy 初始化。
 */
object MgRuntime {

    @Volatile
    private var started = false

    private var executor: ScheduledExecutorService? = null

    @Volatile
    private var clearedWhileDisabled = false

    fun start(application: Application, classLoader: ClassLoader) {
        if (started) return
        started = true

        if (!hookPlayback(application, classLoader)) return
        startPoller(application)

        MLog.i("runtime started, enabled=${MgPrefs.isEnabled(application)}")
    }

    // 9.0.000: Application -> sharedMusicViewModel (og5) -> playback (ge5).
    // 从 getter 的返回类型推断，类名、方法名随 R8 构建改变也不必写死。
    private fun findPlayback(app: Class<*>): Class<*>? {
        val vm = app.declaredMethods.asSequence()
            .filter { it.parameterCount == 0 }
            .map { it.returnType }
            .firstOrNull { type ->
                type.declaredFields.any { it.name == "playback\$delegate" }
            } ?: return null
        return vm.declaredMethods.asSequence()
            .filter { it.parameterCount == 0 }
            .map { it.returnType }
            .distinct()
            .firstOrNull { type ->
                val fields = type.declaredFields.associateBy { it.name }
                val lyrics = fields["lyrics"] ?: return@firstOrNull false
                listOf("currentSong", "progress", "isPlaying", "duration").all { it in fields } &&
                    lyrics.type.declaredFields.any { it.name == "lyricsLines" }
            }
    }

    private fun hookPlayback(application: Application, classLoader: ClassLoader): Boolean =
        runCatching {
            val cls = findPlayback(application.javaClass)
                ?: XposedHelpers.findClassIfExists(Constants.VM_CLASS, classLoader)
                ?: error("No compatible playback class in ${application.javaClass.name}")
            val nested = cls.declaredFields.any { it.name == "lyrics" } &&
                cls.declaredFields.none { it.name == "lyricsLines" }
            val hooks = XposedBridge.hookAllConstructors(cls, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.hasThrowable()) return
                    param.thisObject?.let {
                        MusicState.capture(it, nested)
                        MLog.i("playback captured: ${cls.name}, nestedLyrics=$nested")
                    }
                }
            })
            check(hooks.isNotEmpty()) { "No constructor hooked: ${cls.name}" }
            true
        }.onFailure { MLog.e("hook playback failed", it) }.getOrDefault(false)

    private fun startPoller(application: Application) {
        val ex = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "mg-lyric-poller").apply { isDaemon = true }
        }
        executor = ex
        ex.scheduleWithFixedDelay(
            { tick(application) },
            400L,
            Constants.POLL_INTERVAL_MS,
            TimeUnit.MILLISECONDS,
        )
    }

    private fun tick(application: Application) {
        runCatching {
            if (!MgPrefs.isEnabled(application)) {
                if (!clearedWhileDisabled) {
                    ProviderBridge.clear()
                    clearedWhileDisabled = true
                }
                return@runCatching
            }
            clearedWhileDisabled = false

            val snapshot = MusicState.snapshot()
            if (snapshot == null || snapshot.song == null) {
                ProviderBridge.clear()
                return@runCatching
            }
            ProviderBridge.ensure(application)
            ProviderBridge.push(snapshot)
        }.onFailure { MLog.e("tick failed", it) }
    }
}
