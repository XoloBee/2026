package com.example.screenpet

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

enum class PetCategory {
    IDLE, WALK, RUN, WAVE, POSE, EARS, FACE, BELL, TAIL, PLAY, SLEEP, DRAG, FALL
}

enum class TouchZone(val label: String) {
    EARS("Ears"), FACE("Face"), BELL("Bell"), TAIL("Tail"), BODY("Body")
}

data class PetAnimation(
    val index: Int,
    val code: String,
    val category: PetCategory,
    val durationMs: Long,
    val looping: Boolean,
    val speedScale: Float,
    val bouncePx: Float,
    val swayPx: Float,
    val tiltDeg: Float,
    val squashAmount: Float,
    val phaseOffset: Float,
    val emote: String?
) {
    fun sample(elapsedMs: Long): MotionSample {
        val rawT = if (looping) {
            ((elapsedMs % durationMs.coerceAtLeast(1L)).toFloat() / durationMs.coerceAtLeast(1L))
        } else {
            (elapsedMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
        }
        val envelope = if (looping) 1f else sin(rawT * PI).toFloat().coerceIn(0f, 1f)
        val angle = (rawT * 2.0 * PI + phaseOffset).toFloat()
        val wave = sin(angle)
        val fastWave = sin(angle * 2f)

        val dy = -abs(wave) * bouncePx * envelope
        val dx = wave * swayPx * envelope
        val rotation = fastWave * tiltDeg * envelope
        val scaleDelta = fastWave * squashAmount * envelope

        return MotionSample(
            progress = rawT,
            dx = dx,
            dy = dy,
            rotationDeg = rotation,
            scaleX = 1f + scaleDelta,
            scaleY = 1f - scaleDelta * 0.75f
        )
    }
}

data class MotionSample(
    val progress: Float,
    val dx: Float,
    val dy: Float,
    val rotationDeg: Float,
    val scaleX: Float,
    val scaleY: Float
)

object AnimationCatalog {
    const val TARGET_COUNT = 1024

    val all: List<PetAnimation> by lazy { buildCatalog(TARGET_COUNT) }
    private val byCategory: Map<PetCategory, List<PetAnimation>> by lazy {
        all.groupBy { it.category }
    }

    fun randomFor(category: PetCategory, rng: Random = Random.Default): PetAnimation {
        val pool = byCategory[category].orEmpty()
        return if (pool.isNotEmpty()) pool[rng.nextInt(pool.size)] else all.first()
    }

    fun randomForZone(zone: TouchZone, rng: Random = Random.Default): PetAnimation {
        val cat = when (zone) {
            TouchZone.EARS -> PetCategory.EARS
            TouchZone.FACE -> PetCategory.FACE
            TouchZone.BELL -> PetCategory.BELL
            TouchZone.TAIL -> PetCategory.TAIL
            TouchZone.BODY -> listOf(PetCategory.WAVE, PetCategory.POSE, PetCategory.PLAY).random(rng)
        }
        return randomFor(cat, rng)
    }

    private fun buildCatalog(count: Int): List<PetAnimation> {
        val categories = PetCategory.entries
        val emotesByCat = mapOf(
            PetCategory.IDLE to listOf(null, null, "♪", "~", "♡"),
            PetCategory.WALK to listOf(null, "· · ·", "♪"),
            PetCategory.RUN to listOf("!", ">>", "♡"),
            PetCategory.WAVE to listOf("Hi!", "You're back! ♡", "Heya~"),
            PetCategory.POSE to listOf("♡", "Purr~", "✨"),
            PetCategory.EARS to listOf("Eep!", "Twitch~", "♡"),
            PetCategory.FACE to listOf("Boop!", "Blush ♡", "Hehe~"),
            PetCategory.BELL to listOf("Jingle~", "Ding! ♪", "♡"),
            PetCategory.TAIL to listOf("Swish~", "Hey!", "♡"),
            PetCategory.PLAY to listOf("Meow!", "Play? ♪", "Yarn!"),
            PetCategory.SLEEP to listOf("Zzz...", "zzz ♡", null),
            PetCategory.DRAG to listOf("Whoa!", "Wheee~", "Hold on!"),
            PetCategory.FALL to listOf("Waaah!", "Oof~", "Landing!")
        )

        return List(count) { idx ->
            val num = idx + 1
            val cat = categories[idx % categories.size]
            val variant = (idx / categories.size) + 1
            val isLoop = cat in setOf(PetCategory.IDLE, PetCategory.WALK, PetCategory.RUN, PetCategory.SLEEP, PetCategory.DRAG)

            val baseSpeed = when (cat) {
                PetCategory.RUN -> 8.5f + (variant % 5) * 1.1f
                PetCategory.WALK -> 3.2f + (variant % 4) * 0.7f
                PetCategory.IDLE, PetCategory.SLEEP -> 0f
                else -> (variant % 3 - 1) * 1.8f
            }

            val bounce = when (cat) {
                PetCategory.RUN -> 16f + (variant % 6) * 2.5f
                PetCategory.WALK -> 8f + (variant % 5) * 1.5f
                PetCategory.PLAY, PetCategory.EARS -> 12f + (variant % 4) * 2f
                PetCategory.SLEEP -> 2f
                else -> 6f + (variant % 4) * 1.5f
            }

            val sway = when (cat) {
                PetCategory.WAVE, PetCategory.TAIL, PetCategory.POSE -> 10f + (variant % 5) * 2f
                PetCategory.DRAG -> 14f
                else -> 4f + (variant % 3) * 1.5f
            }

            val tilt = when (cat) {
                PetCategory.FACE, PetCategory.EARS, PetCategory.BELL -> 9f + (variant % 5) * 2f
                PetCategory.DRAG -> 16f
                PetCategory.SLEEP -> 5f
                else -> 4f + (variant % 4) * 1.2f
            }

            val squash = when (cat) {
                PetCategory.RUN, PetCategory.PLAY -> 0.10f + (variant % 4) * 0.015f
                PetCategory.IDLE, PetCategory.SLEEP -> 0.04f + (variant % 3) * 0.01f
                else -> 0.06f + (variant % 4) * 0.012f
            }

            val duration = when (cat) {
                PetCategory.SLEEP -> 1800L + (variant % 6) * 200L
                PetCategory.RUN -> 420L + (variant % 5) * 40L
                PetCategory.WALK -> 650L + (variant % 5) * 50L
                else -> 850L + (variant % 8) * 90L
            }

            val emotePool = emotesByCat[cat].orEmpty()
            val emote = if (emotePool.isNotEmpty()) emotePool[variant % emotePool.size] else null

            PetAnimation(
                index = idx,
                code = "${cat.name}_${num.toString().padStart(4, '0')}",
                category = cat,
                durationMs = duration,
                looping = isLoop,
                speedScale = baseSpeed,
                bouncePx = bounce,
                swayPx = sway,
                tiltDeg = tilt,
                squashAmount = squash,
                phaseOffset = (variant * 0.618f) % (2f * PI.toFloat()),
                emote = emote
            )
        }
    }
}
