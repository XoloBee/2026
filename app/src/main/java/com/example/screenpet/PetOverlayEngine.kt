package com.example.screenpet

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

data class EngineFrameState(
    val x: Int,
    val y: Int,
    val facingRight: Boolean,
    val translationX: Float,
    val translationY: Float,
    val rotationDeg: Float,
    val scaleX: Float,
    val scaleY: Float,
    val activeAnimation: PetAnimation,
    val touchedZone: TouchZone?,
    val emoteText: String?
)

class PetOverlayEngine(
    private var screenWidth: Int,
    private var screenHeight: Int,
    private var viewWidth: Int,
    private var viewHeight: Int
) {
    private val rng = Random.Default

    var x: Float = 160f
        private set
    var y: Float = 320f
        private set

    private var vx: Float = 3.5f
    private var vy: Float = 0f
    private val gravity = 1.35f
    private val floorPaddingPx: Int get() = max(140, viewHeight / 2)

    private var facingRight: Boolean = true
    private var isDragging: Boolean = false
    private var lastTouchedZone: TouchZone? = null

    private var currentAnim: PetAnimation = AnimationCatalog.randomFor(PetCategory.IDLE, rng)
    private var previousAnim: PetAnimation? = null
    private var animStartMs: Long = 0L
    private var blendStartMs: Long = 0L
    private val blendDurationMs: Long = 180L

    private var emoteText: String? = currentAnim.emote
    private var emoteExpiresAtMs: Long = 0L
    private var nextAutonomousSwitchMs: Long = 2200L

    fun updateScreenBounds(width: Int, height: Int, petW: Int, petH: Int) {
        screenWidth = width
        screenHeight = height
        if (petW > 0) viewWidth = petW
        if (petH > 0) viewHeight = petH
        clampPosition()
    }

    fun playAnimation(anim: PetAnimation, nowMs: Long, emoteDurationMs: Long = 1600L) {
        if (anim.index != currentAnim.index) {
            previousAnim = currentAnim
            blendStartMs = nowMs
        }
        currentAnim = anim
        animStartMs = nowMs

        if (anim.speedScale != 0f) {
            val dir = if (anim.speedScale >= 0f) 1f else -1f
            facingRight = dir > 0f
            vx = abs(anim.speedScale) * dir
        }

        if (anim.emote != null) {
            emoteText = anim.emote
            emoteExpiresAtMs = nowMs + emoteDurationMs
        }
    }

    fun triggerRandomFromCategory(category: PetCategory, nowMs: Long) {
        playAnimation(AnimationCatalog.randomFor(category, rng), nowMs)
    }

    fun onTouchDown(relX: Float, relY: Float, nowMs: Long): TouchZone {
        isDragging = true
        vy = 0f
        val zone = detectZone(relX, relY)
        lastTouchedZone = zone

        val reactAnim = when (zone) {
            TouchZone.EARS -> AnimationCatalog.randomFor(PetCategory.EARS, rng)
            TouchZone.FACE -> AnimationCatalog.randomFor(PetCategory.FACE, rng)
            TouchZone.BELL -> AnimationCatalog.randomFor(PetCategory.BELL, rng)
            TouchZone.TAIL -> AnimationCatalog.randomFor(PetCategory.TAIL, rng)
            TouchZone.BODY -> AnimationCatalog.randomFor(PetCategory.DRAG, rng)
        }
        playAnimation(reactAnim, nowMs)
        return zone
    }

    fun onDragMove(newX: Float, newY: Float) {
        x = newX
        y = newY
        clampPosition()
    }

    fun onTouchUp(wasTap: Boolean, nowMs: Long) {
        isDragging = false
        if (wasTap) {
            val zone = lastTouchedZone ?: TouchZone.BODY
            val tapAnim = if (zone == TouchZone.BODY) {
                vy = -14f
                AnimationCatalog.randomFor(PetCategory.PLAY, rng)
            } else {
                AnimationCatalog.randomForZone(zone, rng)
            }
            playAnimation(tapAnim, nowMs)
        } else {
            val floorY = max(0f, (screenHeight - viewHeight - floorPaddingPx).toFloat())
            if (floorY - y > 180f) {
                playAnimation(AnimationCatalog.randomFor(PetCategory.FALL, rng), nowMs)
            } else {
                playAnimation(AnimationCatalog.randomFor(PetCategory.IDLE, rng), nowMs)
            }
        }
        nextAutonomousSwitchMs = nowMs + rng.nextLong(1400L, 2800L)
    }

    fun step(nowMs: Long, dtMs: Long): EngineFrameState {
        val dtFactor = (dtMs / 16.67f).coerceIn(0.25f, 3.0f)

        if (!isDragging) {
            if (!currentAnim.looping && (nowMs - animStartMs) >= currentAnim.durationMs) {
                val floorY = max(0f, (screenHeight - viewHeight - floorPaddingPx).toFloat())
                val nextCat = if (y < floorY - 24f) {
                    PetCategory.FALL
                } else {
                    listOf(
                        PetCategory.IDLE, PetCategory.WALK, PetCategory.RUN,
                        PetCategory.WAVE, PetCategory.POSE, PetCategory.PLAY, PetCategory.SLEEP
                    ).random(rng)
                }
                playAnimation(AnimationCatalog.randomFor(nextCat, rng), nowMs)
                nextAutonomousSwitchMs = nowMs + rng.nextLong(1600L, 3400L)
            } else if (nowMs >= nextAutonomousSwitchMs && currentAnim.looping) {
                val nextCat = listOf(
                    PetCategory.IDLE, PetCategory.WALK, PetCategory.RUN,
                    PetCategory.WAVE, PetCategory.POSE, PetCategory.PLAY, PetCategory.SLEEP
                ).random(rng)
                playAnimation(AnimationCatalog.randomFor(nextCat, rng), nowMs)
                nextAutonomousSwitchMs = nowMs + rng.nextLong(1600L, 3400L)
            }

            if (currentAnim.category == PetCategory.WALK || currentAnim.category == PetCategory.RUN) {
                val dir = if (facingRight) 1f else -1f
                vx = abs(currentAnim.speedScale) * dir
                x += vx * dtFactor

                val maxX = max(0f, (screenWidth - viewWidth).toFloat())
                if (x <= 0f) {
                    x = 0f
                    facingRight = true
                    vx = abs(vx)
                } else if (x >= maxX) {
                    x = maxX
                    facingRight = false
                    vx = -abs(vx)
                }
            }

            vy += gravity * dtFactor
            y += vy * dtFactor

            val floorY = max(0f, (screenHeight - viewHeight - floorPaddingPx).toFloat())
            if (y >= floorY) {
                y = floorY
                if (vy > 7f) {
                    vy = -vy * 0.3f
                } else {
                    vy = 0f
                    if (currentAnim.category == PetCategory.FALL) {
                        playAnimation(AnimationCatalog.randomFor(PetCategory.POSE, rng), nowMs)
                    }
                }
            } else if (y < 20f) {
                y = 20f
                vy = 0f
            }
        }

        val curSample = currentAnim.sample(nowMs - animStartMs)
        val prevSample = previousAnim?.sample(nowMs - animStartMs)
        val blendAlpha = if (previousAnim == null) {
            1f
        } else {
            ((nowMs - blendStartMs).toFloat() / blendDurationMs).coerceIn(0f, 1f)
        }
        if (blendAlpha >= 1f) previousAnim = null

        fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

        val blendedDx = if (prevSample != null) lerp(prevSample.dx, curSample.dx, blendAlpha) else curSample.dx
        val blendedDy = if (prevSample != null) lerp(prevSample.dy, curSample.dy, blendAlpha) else curSample.dy
        val blendedRot = if (prevSample != null) lerp(prevSample.rotationDeg, curSample.rotationDeg, blendAlpha) else curSample.rotationDeg
        val blendedSx = if (prevSample != null) lerp(prevSample.scaleX, curSample.scaleX, blendAlpha) else curSample.scaleX
        val blendedSy = if (prevSample != null) lerp(prevSample.scaleY, curSample.scaleY, blendAlpha) else curSample.scaleY

        val activeEmote = if (nowMs <= emoteExpiresAtMs) emoteText else null

        return EngineFrameState(
            x = x.toInt(),
            y = y.toInt(),
            facingRight = facingRight,
            translationX = blendedDx,
            translationY = blendedDy,
            rotationDeg = blendedRot,
            scaleX = (if (facingRight) 1f else -1f) * blendedSx,
            scaleY = blendedSy,
            activeAnimation = currentAnim,
            touchedZone = lastTouchedZone,
            emoteText = activeEmote
        )
    }

    private fun detectZone(relX: Float, relY: Float): TouchZone {
        val w = max(1f, viewWidth.toFloat())
        val h = max(1f, viewHeight.toFloat())
        val nx = (relX / w).coerceIn(0f, 1f)
        val ny = (relY / h).coerceIn(0f, 1f)

        return when {
            ny < 0.22f -> TouchZone.EARS
            ny < 0.42f -> TouchZone.FACE
            ny < 0.56f -> TouchZone.BELL
            nx > 0.72f && ny in 0.45f..0.78f -> TouchZone.TAIL
            else -> TouchZone.BODY
        }
    }

    private fun clampPosition() {
        val maxX = max(0f, (screenWidth - viewWidth).toFloat())
        val maxY = max(0f, (screenHeight - viewHeight - floorPaddingPx).toFloat())
        x = min(max(0f, x), maxX)
        y = min(max(0f, y), maxY)
    }
}
