package com.example.insolescansandbox.view.arscanner

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.sqrt

data class DomeCoverageState(
    val promptText: String,
    val visitedGrid: List<List<Boolean>>, // [azimuthBin][tiltBin]
    val coveragePercent: Int,
    val currentAzimuthDeg: Float,
    val currentTiltDeg: Float,
    val maxTiltDegrees: Float,
    val isHolding: Boolean,
    val holdProgress: Float, // 0f..1f while holding, 0f otherwise
    // baselineDistance / currentDistance: 1.0 = matched, >1 = too close (looks
    // bigger), <1 = too far (looks smaller) - direct multiplier for a UI circle.
    val distanceSizeRatio: Float,
    // Nearest uncovered cell in the current active ring (rings are worked inner
    // to outer) - null once that ring (or everything) is fully covered.
    val targetAzimuthDeg: Float?,
    val targetTiltBinIndex: Int?,
    // Passive badge only - reaching this does NOT stop/override live guidance,
    // scanning keeps working normally past it (e.g. to cover the rest of the
    // dome, or just get more coverage than the minimum).
    val goalReached: Boolean,
    // True only on the exact update() call where a NEW cell finishes its hold -
    // the trigger for actually taking a photo, not a persisted flag.
    val justCovered: Boolean
)

// Tracks which patches of a shallow dome (spherical cap, up to maxTiltDegrees
// away from straight-overhead) above the anchor have been "covered" by the
// camera - pure position math, no ARCore/Android types, independent of the
// rendering/session code that calls it.
//
// A cell only counts as covered after holding a valid position (correct
// distance, inside dome range, in an uncovered cell) continuously for
// holdDurationMillis - simulating the dwell time an actual photo capture
// would need. Moving away, changing cells, or leaving distance tolerance
// before the hold completes cancels it - no partial credit.
//
// Rings are worked innermost-first: tiltBin 0 must be fully covered before
// any cell in tiltBin 1 can start counting toward a hold.
class DomeCoverageTracker(
    private val azimuthBins: Int = 12,
    private val tiltBins: Int = 2,
    private val maxTiltDegrees: Float = 45f,
    private val distanceToleranceMeters: Float = 0.05f,
    private val holdDurationMillis: Long = 2000L
) {
    // visited[azimuthBin][tiltBin]
    private val visited = Array(azimuthBins) { BooleanArray(tiltBins) }
    private val totalCells = azimuthBins * tiltBins
    private val azimuthStepDeg = 360f / azimuthBins

    private var dwellAzimuthBin = -1
    private var dwellTiltBin = -1
    private var dwellStartTimeMillis = 0L

    fun update(
        cameraX: Float, cameraY: Float, cameraZ: Float,
        anchorX: Float, anchorY: Float, anchorZ: Float,
        currentDistance: Float,
        baselineDistance: Float
    ): DomeCoverageState {
        val distanceDelta = currentDistance - baselineDistance
        // Computed unconditionally (not just when in-tolerance) so the live
        // position indicator still tracks correctly even while too close/far.
        val (azimuthDeg, tiltDeg) = directionFromAnchor(
            cameraX, cameraY, cameraZ, anchorX, anchorY, anchorZ
        )
        val currentAzimuthBin = ((azimuthDeg / 360f) * azimuthBins).toInt().coerceIn(0, azimuthBins - 1)
        val activeRing = firstIncompleteRing()
        val targetAzimuthBin = nearestUncoveredAzimuthBin(currentAzimuthBin, activeRing)
        val targetAzimuthDeg = targetAzimuthBin?.let { (it + 0.5f) * azimuthStepDeg }
        val targetTiltBinIndex = if (targetAzimuthBin != null) activeRing else null

        var promptText: String
        var isHolding = false
        var holdProgress = 0f
        var justCovered = false

        when {
            distanceDelta > distanceToleranceMeters -> {
                promptText = "Move closer"
                resetDwell()
            }
            distanceDelta < -distanceToleranceMeters -> {
                promptText = "Move farther"
                resetDwell()
            }
            tiltDeg > maxTiltDegrees -> {
                promptText = "Point more overhead - out of dome range"
                resetDwell()
            }
            else -> {
                val azimuthBin = currentAzimuthBin
                val tiltBin = ((tiltDeg / maxTiltDegrees) * tiltBins).toInt().coerceIn(0, tiltBins - 1)

                if (tiltBin > activeRing) {
                    promptText = "Finish the inner circle first"
                    resetDwell()
                } else if (visited[azimuthBin][tiltBin]) {
                    promptText = "Already covered - move to a new area"
                    resetDwell()
                } else {
                    val now = System.currentTimeMillis()
                    if (dwellAzimuthBin != azimuthBin || dwellTiltBin != tiltBin) {
                        // Entered a new (uncovered) cell - start the hold timer fresh.
                        dwellAzimuthBin = azimuthBin
                        dwellTiltBin = tiltBin
                        dwellStartTimeMillis = now
                    }
                    val elapsed = now - dwellStartTimeMillis
                    if (elapsed >= holdDurationMillis) {
                        visited[azimuthBin][tiltBin] = true
                        justCovered = true
                        promptText = "Covered!"
                        resetDwell()
                    } else {
                        isHolding = true
                        holdProgress = (elapsed.toFloat() / holdDurationMillis).coerceIn(0f, 1f)
                        promptText = "Hold still..."
                    }
                }
            }
        }

        val coveredCount = visited.sumOf { row -> row.count { it } }
        val coveragePercent = (coveredCount * 100) / totalCells

        val distanceSizeRatio = if (currentDistance > 1e-4f) baselineDistance / currentDistance else 1f

        return DomeCoverageState(
            promptText = promptText,
            visitedGrid = visited.map { it.toList() },
            coveragePercent = coveragePercent,
            currentAzimuthDeg = azimuthDeg,
            currentTiltDeg = tiltDeg,
            maxTiltDegrees = maxTiltDegrees,
            isHolding = isHolding,
            holdProgress = holdProgress,
            distanceSizeRatio = distanceSizeRatio,
            targetAzimuthDeg = targetAzimuthDeg,
            targetTiltBinIndex = targetTiltBinIndex,
            goalReached = coveragePercent >= 75,
            justCovered = justCovered
        )
    }

    private fun resetDwell() {
        dwellAzimuthBin = -1
        dwellTiltBin = -1
    }

    // Lowest-indexed ring (0 = innermost, nearest overhead) that still has any
    // uncovered cell. Returns tiltBins if everything is fully covered.
    private fun firstIncompleteRing(): Int {
        for (ring in 0 until tiltBins) {
            if ((0 until azimuthBins).any { !visited[it][ring] }) return ring
        }
        return tiltBins
    }

    private fun nearestUncoveredAzimuthBin(currentAzimuthBin: Int, ring: Int): Int? {
        if (ring >= tiltBins) return null
        var best: Int? = null
        var bestDistance = Int.MAX_VALUE
        for (a in 0 until azimuthBins) {
            if (!visited[a][ring]) {
                val direct = abs(a - currentAzimuthBin)
                val wrapped = azimuthBins - direct
                val distance = min(direct, wrapped)
                if (distance < bestDistance) {
                    bestDistance = distance
                    best = a
                }
            }
        }
        return best
    }

    private fun directionFromAnchor(
        cameraX: Float, cameraY: Float, cameraZ: Float,
        anchorX: Float, anchorY: Float, anchorZ: Float
    ): Pair<Float, Float> {
        val dx = cameraX - anchorX
        val dy = cameraY - anchorY
        val dz = cameraZ - anchorZ
        val length = sqrt(dx * dx + dy * dy + dz * dz)
        if (length < 1e-4f) return 0f to 0f

        // Assumes the anchor's surface is roughly horizontal (world-space "up" ~
        // (0,1,0)) rather than reading the anchor's own orientation - a
        // deliberate simplification, reasonable for a foot/insole on a table.
        val tiltDeg = Math.toDegrees(acos((dy / length).coerceIn(-1f, 1f)).toDouble()).toFloat()
        var azimuthDeg = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
        if (azimuthDeg < 0f) azimuthDeg += 360f
        return azimuthDeg to tiltDeg
    }
}
