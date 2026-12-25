package hu.csalad.messenger.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class Accent(val label: String) {
    GREEN("Zöld"), BLUE("Kék"), PURPLE("Lila"), RED("Piros"), ORANGE("Narancs"), PINK("Rózsaszín")
}

enum class DarkMode(val label: String) { SYSTEM("Telefon szerint"), LIGHT("Világos"), DARK("Sötét") }

enum class Wallpaper(val label: String) {
    NONE("Sima"), TINT("Színes"), GRADIENT("Átmenet"), PHOTO("Saját kép")
}

/** A kinézet beállításai; csak ezen a telefonon érvényesek. */
object Look {
    private const val PREFS = "kinezet"

    var accent by mutableStateOf(Accent.GREEN)
        private set
    var darkMode by mutableStateOf(DarkMode.SYSTEM)
        private set
    var wallpaper by mutableStateOf(Wallpaper.NONE)
        private set

    /** A saját háttérkép, ha van kiválasztva. */
    var photo by mutableStateOf<Bitmap?>(null)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun photoFile(context: Context) = File(context.filesDir, "hatter.jpg")

    fun load(context: Context) {
        val prefs = prefs(context)
        accent = Accent.entries.firstOrNull { it.name == prefs.getString("accent", null) }
            ?: Accent.GREEN
        darkMode = DarkMode.entries.firstOrNull { it.name == prefs.getString("dark", null) }
            ?: DarkMode.SYSTEM
        wallpaper = Wallpaper.entries.firstOrNull { it.name == prefs.getString("wallpaper", null) }
            ?: Wallpaper.NONE
    }

    fun choose(context: Context, value: Accent) {
        accent = value
        prefs(context).edit().putString("accent", value.name).apply()
    }

    fun choose(context: Context, value: DarkMode) {
        darkMode = value
        prefs(context).edit().putString("dark", value.name).apply()
    }

    fun choose(context: Context, value: Wallpaper) {
        wallpaper = value
        prefs(context).edit().putString("wallpaper", value.name).apply()
    }

    suspend fun setPhoto(context: Context, uri: Uri) {
        val bytes = Images.compress(context, uri)
        withContext(Dispatchers.IO) { photoFile(context).writeBytes(bytes) }
        photo = Images.fromBytes(bytes)
        choose(context, Wallpaper.PHOTO)
    }

    suspend fun loadPhoto(context: Context) {
        val file = photoFile(context)
        if (photo == null && file.exists()) photo = Images.load(file, 1600)
    }
}
