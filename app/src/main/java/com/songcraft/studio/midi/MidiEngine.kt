// app/src/main/java/com/songcraft/studio/midi/MidiEngine.kt
package com.songcraft.studio.midi

import com.songcraft.studio.data.model.midi.NoteModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Advanced MIDI 2.0 Engine with MPE support
 */
class MidiEngine {

    // MIDI 2.0 Per-Note Controllers
    data class PerNoteExpression(
        val noteId: String,
        val pitchBend: List<AutomationPoint> = emptyList(), // Per-note pitch
        val timbre: List<AutomationPoint> = emptyList(), // Brightness/filter
        val pressure: List<AutomationPoint> = emptyList(), // Aftertouch
        val modulation: List<AutomationPoint> = emptyList()
    )

    data class AutomationPoint(
        val tick: Long,
        val value: Float // 0.0 to 1.0
    )

    // Chord Detection
    suspend fun detectChords(notes: List<NoteModel>): Result<List<DetectedChord>> {
        return withContext(Dispatchers.Default) {
            try {
                val chords = mutableListOf<DetectedChord>()

                // Group notes by time (within 240 ticks = 1/8 note)
                val groupedNotes = notes.groupBy { it.startTick / 240 }

                groupedNotes.forEach { (tick, simultaneousNotes) ->
                    if (simultaneousNotes.size >= 2) {
                        val pitches = simultaneousNotes.map { it.midiNote % 12 }.sorted()
                        val chord = analyzeChord(pitches)
                        if (chord != null) {
                            chords.add(
                                DetectedChord(
                                    startTick = tick * 240,
                                    rootNote = simultaneousNotes.minOf { it.midiNote },
                                    chordType = chord,
                                    notes = simultaneousNotes.map { it.midiNote }
                                )
                            )
                        }
                    }
                }

                Result.success(chords)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private fun analyzeChord(pitchClasses: List<Int>): ChordType? {
        val intervals = pitchClasses.zipWithNext { a, b -> b - a }

        return when {
            // Major (root, major third, perfect fifth)
            intervals.size >= 2 && intervals[0] == 4 && intervals[1] == 3 -> ChordType.MAJOR
            // Minor (root, minor third, perfect fifth)
            intervals.size >= 2 && intervals[0] == 3 && intervals[1] == 4 -> ChordType.MINOR
            // Diminished
            intervals.size >= 2 && intervals[0] == 3 && intervals[1] == 3 -> ChordType.DIMINISHED
            // Augmented
            intervals.size >= 2 && intervals[0] == 4 && intervals[1] == 4 -> ChordType.AUGMENTED
            // 7th chords
            intervals.size >= 3 -> analyzeSeventhChord(intervals)
            else -> null
        }
    }

    private fun analyzeSeventhChord(intervals: List<Int>): ChordType? {
        return when {
            intervals.take(3) == listOf(4, 3, 4) -> ChordType.MAJOR_7
            intervals.take(3) == listOf(3, 4, 3) -> ChordType.MINOR_7
            intervals.take(3) == listOf(4, 3, 3) -> ChordType.DOMINANT_7
            intervals.take(3) == listOf(3, 3, 4) -> ChordType.HALF_DIMINISHED_7
            intervals.take(3) == listOf(3, 3, 3) -> ChordType.DIMINISHED_7
            else -> null
        }
    }

    // Chord Suggestions
    suspend fun suggestNextChords(
        currentChord: DetectedChord,
        key: String,
        scale: String
    ): Result<List<ChordSuggestion>> {
        return withContext(Dispatchers.Default) {
            try {
                val suggestions = mutableListOf<ChordSuggestion>()

                // Common chord progressions
                when (currentChord.chordType) {
                    ChordType.MAJOR -> {
                        suggestions.add(ChordSuggestion(ChordType.MINOR, "ii", 0.9f))
                        suggestions.add(ChordSuggestion(ChordType.MAJOR, "IV", 0.8f))
                        suggestions.add(ChordSuggestion(ChordType.DOMINANT_7, "V7", 0.7f))
                    }
                    ChordType.MINOR -> {
                        suggestions.add(ChordSuggestion(ChordType.MAJOR, "V", 0.85f))
                        suggestions.add(ChordSuggestion(ChordType.MAJOR, "I", 0.75f))
                    }
                    else -> {
                        suggestions.add(ChordSuggestion(ChordType.MAJOR, "I", 0.6f))
                    }
                }

                Result.success(suggestions)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    // Groove Quantize
    suspend fun applyGroove(
        notes: List<NoteModel>,
        groove: GrooveTemplate
    ): Result<List<NoteModel>> {
        return withContext(Dispatchers.Default) {
            try {
                val quantized = notes.map { note ->
                    val beatPosition = (note.startTick % groove.gridTicks).toFloat() / groove.gridTicks
                    val swingOffset = groove.getSwingOffset(beatPosition)
                    val velocityAdjust = groove.getVelocityAdjust(beatPosition)
                    val lengthAdjust = groove.getLengthAdjust(beatPosition)

                    note.copy(
                        startTick = note.startTick + swingOffset,
                        endTick = note.endTick + lengthAdjust,
                        velocity = (note.velocity * velocityAdjust).toInt().coerceIn(1, 127)
                    )
                }
                Result.success(quantized)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    // MIDI Transformer
    suspend fun transformMidi(
        notes: List<NoteModel>,
        transformation: MidiTransformation
    ): Result<List<NoteModel>> {
        return withContext(Dispatchers.Default) {
            try {
                val transformed = when (transformation) {
                    is MidiTransformation.Transpose ->
                        notes.map { it.copy(midiNote = (it.midiNote + transformation.semitones).coerceIn(0, 127)) }

                    is MidiTransformation.Velocity ->
                        notes.map {
                            val newVel = (it.velocity + transformation.change).coerceIn(1, 127)
                            it.copy(velocity = newVel)
                        }

                    is MidiTransformation.TimeStretch ->
                        notes.map {
                            val duration = it.endTick - it.startTick
                            it.copy(
                                startTick = (it.startTick * transformation.ratio).toLong(),
                                endTick = (it.startTick * transformation.ratio).toLong() + duration
                            )
                        }

                    is MidiTransformation.Reverse ->
                        notes.map {
                            val duration = it.endTick - it.startTick
                            val maxTick = notes.maxOf { it.endTick }
                            it.copy(
                                startTick = maxTick - it.endTick,
                                endTick = maxTick - it.endTick + duration
                            )
                        }

                    is MidiTransformation.Legato ->
                        notes.sortedBy { it.startTick }.zipWithNext { current, next ->
                            current.copy(endTick = next.startTick - 1)
                        } + notes.last()
                }

                Result.success(transformed)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }
}

// Data Classes
data class DetectedChord(
    val startTick: Long,
    val rootNote: Int,
    val chordType: ChordType,
    val notes: List<Int>
)

enum class ChordType(val displayName: String) {
    MAJOR("Major"),
    MINOR("Minor"),
    DIMINISHED("Diminished"),
    AUGMENTED("Augmented"),
    MAJOR_7("Major 7th"),
    MINOR_7("Minor 7th"),
    DOMINANT_7("Dominant 7th"),
    HALF_DIMINISHED_7("Half Diminished 7th"),
    DIMINISHED_7("Diminished 7th"),
    SUS2("Sus2"),
    SUS4("Sus4"),
    ADD9("Add9"),
    SIXTH("6th")
}

data class ChordSuggestion(
    val chordType: ChordType,
    val romanNumeral: String,
    val confidence: Float
)

// Groove Templates
data class GrooveTemplate(
    val name: String,
    val gridTicks: Long = 480L, // 16th note
    val swingAmount: Float = 0f, // 0 to 100
    val velocityPattern: List<Float> = listOf(1f, 0.8f, 0.9f, 0.7f), // Accent pattern
    val lengthPattern: List<Float> = listOf(1f, 1f, 1f, 1f), // Note length multipliers
    val timing: List<Long> = emptyList() // Custom timing offsets
) {
    fun getSwingOffset(beatPosition: Float): Long {
        if (swingAmount == 0f) return 0L

        // Swing on even 16th notes
        val isEvenSixteenth = (beatPosition * 4) % 2f >= 1f
        return if (isEvenSixteenth) {
            ((gridTicks * swingAmount / 200f).toLong())
        } else {
            0L
        }
    }

    fun getVelocityAdjust(beatPosition: Float): Float {
        val index = (beatPosition * velocityPattern.size).toInt()
        return velocityPattern.getOrElse(index) { 1f }
    }

    fun getLengthAdjust(beatPosition: Float): Long {
        val index = (beatPosition * lengthPattern.size).toInt()
        val multiplier = lengthPattern.getOrElse(index) { 1f }
        return ((gridTicks * multiplier) - gridTicks).toLong()
    }

    companion object {
        val STRAIGHT = GrooveTemplate("Straight", swingAmount = 0f)
        val SWING_LIGHT = GrooveTemplate("Light Swing", swingAmount = 33f)
        val SWING_HEAVY = GrooveTemplate("Heavy Swing", swingAmount = 66f)
        val SHUFFLE = GrooveTemplate("Shuffle", swingAmount = 75f)
        val HALF_TIME_SHUFFLE = GrooveTemplate(
            "Half-Time Shuffle",
            velocityPattern = listOf(1f, 0.6f, 0.7f, 0.5f, 0.9f, 0.6f, 0.7f, 0.5f)
        )
        val TRAP = GrooveTemplate(
            "Trap",
            velocityPattern = listOf(1f, 0.3f, 0.6f, 0.4f, 0.8f, 0.4f, 0.7f, 0.3f)
        )
    }
}

// MIDI Transformations
sealed class MidiTransformation {
    data class Transpose(val semitones: Int) : MidiTransformation()
    data class Velocity(val change: Int) : MidiTransformation()
    data class TimeStretch(val ratio: Float) : MidiTransformation()
    data class Reverse(val enabled: Boolean = true) : MidiTransformation()
    data class Legato(val enabled: Boolean = true) : MidiTransformation()
}

// app/src/main/java/com/songcraft/studio/midi/ScaleEngine.kt
package com.songcraft.studio.midi

/**
 * Advanced scale and music theory engine
 */
class ScaleEngine {

    data class Scale(
        val name: String,
        val intervals: List<Int>, // Semitones from root
        val description: String
    )

    companion object {
        val SCALES = mapOf(
            "Major" to Scale("Major", listOf(0, 2, 4, 5, 7, 9, 11), "Happy, bright sound"),
            "Minor" to Scale("Minor (Natural)", listOf(0, 2, 3, 5, 7, 8, 10), "Sad, dark sound"),
            "Harmonic Minor" to Scale("Harmonic Minor", listOf(0, 2, 3, 5, 7, 8, 11), "Exotic, classical"),
            "Melodic Minor" to Scale("Melodic Minor", listOf(0, 2, 3, 5, 7, 9, 11), "Jazz, sophisticated"),
            "Dorian" to Scale("Dorian", listOf(0, 2, 3, 5, 7, 9, 10), "Jazz, folk"),
            "Phrygian" to Scale("Phrygian", listOf(0, 1, 3, 5, 7, 8, 10), "Spanish, metal"),
            "Lydian" to Scale("Lydian", listOf(0, 2, 4, 6, 7, 9, 11), "Dreamy, floating"),
            "Mixolydian" to Scale("Mixolydian", listOf(0, 2, 4, 5, 7, 9, 10), "Rock, blues"),
            "Pentatonic Major" to Scale("Pentatonic Major", listOf(0, 2, 4, 7, 9), "Simple, catchy"),
            "Pentatonic Minor" to Scale("Pentatonic Minor", listOf(0, 3, 5, 7, 10), "Blues, rock"),
            "Blues" to Scale("Blues", listOf(0, 3, 5, 6, 7, 10), "Blues, rock"),
            "Whole Tone" to Scale("Whole Tone", listOf(0, 2, 4, 6, 8, 10), "Dreamy, ambiguous"),
            "Diminished" to Scale("Diminished", listOf(0, 2, 3, 5, 6, 8, 9, 11), "Jazz, tension"),
            "Chromatic" to Scale("Chromatic", listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11), "All notes")
        )
    }

    fun getNotesInScale(key: String, scaleName: String): List<Int> {
        val keyIndex = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B").indexOf(key)
        if (keyIndex == -1) return emptyList()

        val scale = SCALES[scaleName] ?: return emptyList()
        val notes = mutableListOf<Int>()

        for (octave in 0..10) {
            scale.intervals.forEach { interval ->
                val note = 12 + keyIndex + (octave * 12) + interval
                if (note in 0..127) notes.add(note)
            }
        }

        return notes.sorted()
    }
}