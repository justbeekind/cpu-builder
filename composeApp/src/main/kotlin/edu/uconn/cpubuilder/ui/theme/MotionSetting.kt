package edu.uconn.cpubuilder.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import edu.uconn.cpubuilder.PREFS_NODE_PATH
import java.util.prefs.Preferences

/** Where the chosen motion level is kept between runs. Only [MotionLevel.Full] and [MotionLevel.Reduced] are ever stored. */
interface MotionPreference {
    fun load(): MotionLevel?
    fun store(level: MotionLevel)
}

class PrefsMotionPreference(private val node: Preferences = Preferences.userRoot().node(PREFS_NODE_PATH)) : MotionPreference {
    override fun load(): MotionLevel? = node.get(KEY, null)?.let { name -> listOf(MotionLevel.Full, MotionLevel.Reduced).firstOrNull { it.name == name } }

    override fun store(level: MotionLevel) {
        node.put(KEY, level.name)
        runCatching { node.flush() }
    }

    private companion object {
        const val KEY = "motion"
    }
}

class MemoryMotionPreference(private var value: MotionLevel? = null) : MotionPreference {
    override fun load() = value

    override fun store(level: MotionLevel) {
        value = level
    }
}

/** The motion level for this run: [env] (`off`, `reduced` or `full`) if it names one, else [stored], else full. */
fun resolveMotion(env: String?, stored: MotionLevel?): MotionLevel =
    when (env?.trim()?.lowercase()) {
        "off" -> MotionLevel.Off
        "reduced" -> MotionLevel.Reduced
        "full" -> MotionLevel.Full
        else -> stored ?: MotionLevel.Full
    }

/** The motion level. Changing it stores it; an override from the environment is only stored once the player changes it. */
class MotionState(private val preference: MotionPreference, env: String?) {
    var level by mutableStateOf(resolveMotion(env, preference.load()))
        private set

    fun set(value: MotionLevel) {
        level = value
        if (value != MotionLevel.Off) preference.store(value)
    }
}

/** The motion setting the help sheet changes; null where nothing stores one (most tests), and the switch is not shown. */
val LocalMotionSetting = compositionLocalOf<MotionState?> { null }

/** Provides [setting]'s level as [LocalMotion] and the setting itself to the help sheet. */
@Composable
fun ProvidesMotion(setting: MotionState, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMotion provides setting.level, LocalMotionSetting provides setting, content = content)
}
