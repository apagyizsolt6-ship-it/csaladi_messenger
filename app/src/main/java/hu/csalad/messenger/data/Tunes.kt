package hu.csalad.messenger.data

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** A beépített hangok: az app maga állítja elő őket a hangjegyekből, ezért nem foglalnak helyet. */
enum class Voice { BELL, SOFT, PHONE, CHIP }

enum class TuneGroup(val label: String) {
    RING("🔔 Csengők"),
    MELODY("🎶 Dallamok"),
    CLASSIC("🎻 Klasszikus"),
    FUNNY("🤪 Vicces"),
    HOLIDAY("🎄 Ünnepi"),
    MESSAGE("💬 Üzenethang")
}

/** A hangjegyek: pl. „C5 E5*2 -”; a csillag a hosszt szorozza, a kötőjel szünet. */
class Tune(
    val id: String,
    val name: String,
    val sub: String,
    val group: TuneGroup,
    val voice: Voice,
    val step: Int,
    val notes: String
)

private fun ring(id: String, name: String, sub: String, voice: Voice, step: Int, notes: String) =
    Tune(id, name, sub, TuneGroup.RING, voice, step, notes)
private fun melody(id: String, name: String, sub: String, voice: Voice, step: Int, notes: String) =
    Tune(id, name, sub, TuneGroup.MELODY, voice, step, notes)
private fun classic(id: String, name: String, sub: String, step: Int, notes: String) =
    Tune(id, name, sub, TuneGroup.CLASSIC, Voice.BELL, step, notes)
private fun funny(id: String, name: String, sub: String, voice: Voice, step: Int, notes: String) =
    Tune(id, name, sub, TuneGroup.FUNNY, voice, step, notes)
private fun holiday(id: String, name: String, sub: String, step: Int, notes: String) =
    Tune(id, name, sub, TuneGroup.HOLIDAY, Voice.BELL, step, notes)
private fun message(id: String, name: String, voice: Voice, step: Int, notes: String) =
    Tune(id, name, "rövid jelzés", TuneGroup.MESSAGE, voice, step, notes)

val TUNES: List<Tune> = listOf(
    ring("telefon", "Klasszikus telefon", "régi vonalas", Voice.PHONE, 400, "A5*2 A5*2 -*4 A5*2 A5*2 -*5"),
    ring("digitalis", "Digitális", "csipogó", Voice.CHIP, 100, "E6 - E6 - E6 -*3 E6 - E6 - E6 -*8"),
    ring("csengettyu", "Csengettyű", "tiszta", Voice.BELL, 180, "E6 C6 E6 C6 -*3 E6 C6 E6 C6 -*6"),
    ring("harang", "Harangjáték", "öblös", Voice.BELL, 380, "E5 C5 D5 G4*2 -  G4 D5 E5 C5*2 -*2"),
    ring("gong", "Gong", "mély", Voice.BELL, 700, "C4*2 G3*2 -"),
    ring("hullam", "Hullám", "emelkedő", Voice.SOFT, 130, "C5 E5 G5 C6 E6 C6 G5 E5 -*3"),
    ring("pittyegs", "Kettős pittyegés", "határozott", Voice.PHONE, 150, "C6 G6 -  C6 G6 -*8"),

    melody("harmat", "Reggeli harmat", "lágy, lassú", Voice.SOFT, 320, "C5 E5 G5*2 A5 G5 E5*2 F5 D5 E5 C5*2 -*2"),
    melody("csillagpor", "Csillagpor", "csilingelő", Voice.BELL, 150, "G5 B5 D6 G6 - F#6 D6 B5 A5 C6 E6 A6 - G6*2 -*3"),
    melody("seta", "Nyári séta", "vidám", Voice.BELL, 190, "C5 D5 E5 G5 E5 G5 A5*2 G5 E5 D5 E5 C5*2 -*2"),
    melody("estifeny", "Esti fény", "nyugodt", Voice.SOFT, 360, "A4 C5 E5*2 D5 C5 B4*2 C5 A4*3 -"),
    melody("robotdisco", "Robotdisco", "pörgős", Voice.CHIP, 120, "C5 C6 G5 C6 A#4 A#5 F5 A#5 C5 C6 G5 C6 D#5 F5 G5*2 -*2"),
    melody("tengerpart", "Tengerpart", "laza", Voice.SOFT, 220, "E5 G5 - A5 G5 - E5 D5 - E5 C5*3 -*2"),
    melody("indulas", "Indulás!", "energikus", Voice.CHIP, 130, "G4 G4 C5 - G4 C5 E5*2 - E5 F5 E5 D5 C5*3 -*2"),
    melody("alomutazas", "Álomutazás", "ringató", Voice.SOFT, 280, "F4 A4 C5 F5 E5 C5 A4*2 G4 A#4 D5 G5 F5*3 -"),

    classic("elise", "Für Elise", "Beethoven", 180,
        "E5 D#5 E5 D#5 E5 B4 D5 C5 A4*2 - C4 E4 A4 B4*2 - E4 G#4 B4 C5*2 - E4 E5 D#5 E5 D#5 E5 B4 D5 C5 A4*3 -*2"),
    classic("oromoda", "Örömóda", "Beethoven", 300,
        "E5 E5 F5 G5 G5 F5 E5 D5 C5 C5 D5 E5 E5*2 D5 D5*2 E5 E5 F5 G5 G5 F5 E5 D5 C5 C5 D5 E5 D5*2 C5 C5*2 -"),
    classic("ejizene", "Kis éji zene", "Mozart", 170,
        "G5*2 - D5 G5*2 - D5 G5 D5 G5 B5 D6*2 -*2 C6*2 - A5 C6*2 - A5 C6 A5 F#5 A5 D5*2 -*3"),
    classic("torok", "Török induló", "Mozart", 140,
        "B4 A4 G#4 A4 C5*2 - D5 C5 B4 C5 E5*2 - F5 E5 D#5 E5 B5 A5 G#5 A5 B5 A5 G#5 A5 C6*4 -*3"),
    classic("tavasz", "Tavasz", "Vivaldi", 250,
        "E5 G#5 G#5 G#5 F#5 E5 B5*3 B5 A5 G#5 G#5 G#5 F#5 E5 B5*3 B5 A5 G#5 A5 B5 A5 G#5*2 F#5*2 D#5 B4*3 -*2"),
    classic("kanon", "Kánon", "Pachelbel", 380,
        "F#5 E5 D5 C#5 B4 A4 B4 C#5 D5 C#5 B4 A4 G4 F#4 G4 E4 -"),
    classic("radetzky", "Radetzky-induló", "Strauss", 140,
        "D5 D5 D5*2 - D5 D5 D5*2 - D5 D5 D5 E5 F#5*2 G5 F#5 E5*2 - E5 E5 E5*2 - E5 E5 E5*2 D5*4 -*3"),

    funny("kakukk", "Kakukk", "az órából", Voice.SOFT, 300, "E5 C5*2 -*2 E5 C5*2 -*4"),
    funny("bekas", "Békakoncert", "brekeke", Voice.CHIP, 90, "C3 G3 - C3 G3 -*5 D3 A3 - D3 A3 -*8"),
    funny("ufo", "Ufó", "földönkívüli", Voice.SOFT, 70, "C5 E5 G5 B5 D6 F6 A6 F6 D6 B5 G5 E5 C5 E5 G5 B5 D6 F6 A6*4 -*6"),
    funny("cirkusz", "Cirkusz", "bohócos", Voice.CHIP, 120, "C6 B5 A#5 A5 G#5 G5 F#5 F5 E5 - F5 - G5 - C5*3 -*3"),
    funny("sziren", "Mentőautó", "nínó", Voice.PHONE, 500, "A5 E5 A5 E5 A5 E5 -"),
    funny("kiseger", "Kisegér", "cincogó", Voice.BELL, 80, "B6 - B6 A6 - B6 -*6 A6 - A6 G6 - A6 -*9"),
    funny("tada", "Tadaa!", "győzelmi", Voice.CHIP, 130, "C5 E5 G5 C6*2 - G5 C6*6 -*5"),

    holiday("csingiling", "Csingiling", "téli", 210,
        "E5 E5 E5*2 E5 E5 E5*2 E5 G5 C5 D5 E5*4 F5 F5 F5 F5 F5 E5 E5 E5 E5 D5 D5 E5 D5*2 G5*2 -*2"),
    holiday("csendesej", "Csendes éj", "karácsony", 350,
        "G5 A5 G5 E5*3 G5 A5 G5 E5*3 D6*2 D6 B5*3 C6*2 C6 G5*3 -"),
    holiday("boldog", "Boldog karácsonyt", "vidám ünnepi", 240,
        "D5 G5 G5 A5 G5 F#5 E5 E5 E5 A5 A5 B5 A5 G5 F#5 D5 D5 B5 B5 C6 B5 A5 G5 E5 D5 D5 E5 A5 F#5 G5*3 -"),
    holiday("szulinap", "Szülinapi", "tortához", 300,
        "G4 G4 A4*2 G4*2 C5*2 B4*4 G4 G4 A4*2 G4*2 D5*2 C5*4 -"),
    holiday("bociboci", "Boci, boci tarka", "gyerekdal", 280,
        "C5 E5 C5 E5 G5*2 G5*2 C5 E5 C5 E5 G5*2 G5*2 C6 B5 A5 G5 F5*2 A5*2 G5 F5 E5 D5 C5*2 C5*2 -"),

    message("vizcsepp", "Vízcsepp", Voice.SOFT, 80, "C6 G6"),
    message("csilingeles", "Csilingelés", Voice.BELL, 90, "E6 G6 C7"),
    message("bugyborek", "Bugyborék", Voice.SOFT, 60, "C5 E5 A5 D6"),
    message("kopp", "Kopp-kopp", Voice.CHIP, 90, "G4 - G4"),
    message("pling", "Pling", Voice.BELL, 250, "A6"),
    message("futty", "Füttyszó", Voice.SOFT, 110, "G5 D6 - B5")
)

fun tune(id: String?): Tune? = TUNES.firstOrNull { it.id == id }

/** A hangjegy frekvenciája; az A4 440 Hz. */
fun frequency(note: String): Double {
    val letters = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)
    val sharp = if (note.getOrNull(1) == '#') 1 else 0
    val semitone = letters.getValue(note[0]) + sharp
    val octave = note.substring(1 + sharp).toInt()
    return 440.0 * 2.0.pow((semitone - 9) / 12.0 + (octave - 4))
}

/** (frekvencia vagy 0 szünetnél, hossz ezredmásodpercben) párok. */
fun parseNotes(tune: Tune): List<Pair<Double, Int>> =
    tune.notes.split(' ').filter { it.isNotEmpty() }.map { token ->
        val parts = token.split('*')
        val length = tune.step * (parts.getOrNull(1)?.toInt() ?: 1)
        (if (parts[0] == "-") 0.0 else frequency(parts[0])) to length
    }

const val SAMPLE_RATE = 22050

/** A dallam 16 bites mono WAV-fájlként. */
fun wav(tune: Tune): ByteArray {
    val notes = parseNotes(tune)
    val total = notes.sumOf { SAMPLE_RATE * it.second / 1000 }
    val out = ByteBuffer.allocate(44 + total * 2).order(ByteOrder.LITTLE_ENDIAN)
    out.put("RIFF".toByteArray()).putInt(36 + total * 2).put("WAVE".toByteArray())
    out.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        .putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 2).putShort(2).putShort(16)
    out.put("data".toByteArray()).putInt(total * 2)
    for ((hz, millis) in notes) {
        val count = SAMPLE_RATE * millis / 1000
        for (i in 0 until count) {
            out.putShort(if (hz == 0.0) 0 else sample(tune.voice, hz, i, count))
        }
    }
    return out.array()
}

private fun sample(voice: Voice, hz: Double, i: Int, count: Int): Short {
    val t = i.toDouble() / SAMPLE_RATE
    val phase = 2 * PI * hz * t
    val wave = when (voice) {
        Voice.BELL -> (sin(phase) + 0.4 * sin(2 * phase) + 0.15 * sin(3 * phase)) / 1.55 * exp(-t * 3.5)
        Voice.SOFT -> (sin(phase) + 0.15 * sin(2 * phase)) / 1.15 * exp(-t * 1.5)
        // Gyors rezegtetés, mint a régi telefonok csengője
        Voice.PHONE -> (sin(phase) + sin(phase * 1.25)) / 2 * (0.6 + 0.4 * sin(2 * PI * 20 * t))
        Voice.CHIP -> (sin(phase) + sin(3 * phase) / 3 + sin(5 * phase) / 5) * 0.65
    }
    // Rövid fel- és lefutás, hogy ne kattogjon a hangok határán
    val edge = SAMPLE_RATE / 200
    val envelope = min(1.0, min(i, count - 1 - i).toDouble() / edge)
    return (wave * envelope * 0.85 * Short.MAX_VALUE).toInt()
        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
}
