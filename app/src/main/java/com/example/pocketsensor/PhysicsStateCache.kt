package com.example.pocketsensor

/**
 * Lightweight in-memory cache so leaving any Physics screen to the Home menu
 * and reopening it restores your latest layout and settings instantly with zero lag.
 * Stores only plain data copies (no Context or View references -> zero memory leaks).
 */
object PhysicsStateCache {

    data class OpticsSnapshot(
        val tabIdx: Int,
        val elements: List<OpticsPlaygroundView.OpticsElement>,
        val viewScale: Float,
        val viewPanX: Float,
        val viewPanY: Float,
        val showPrincipalAxis: Boolean,
        val showGround: Boolean,
        val snapEnabled: Boolean,
        val showFieldOfView: Boolean,
        val refN1: Float,
        val refN2: Float,
        val refIncidenceDeg: Float,
        val refSourceKind: OpticsPlaygroundView.SourceKind,
        val refSourceHeight: Float,
        val refDepth: Float,
        val prismApexDeg: Float,
        val prismIor: Float,
        val prismIncidenceDeg: Float,
        val prismDisperse: Boolean,
        val solverType: OpticsPlaygroundView.SolverType,
        val solverFocalCm: Float,
        val solverObjDistCm: Float,
        val solverObjHeightCm: Float
    )

    data class ElectricitySnapshot(
        val tabIdx: Int,
        val calcMode: Int,
        val circuitComps: List<CircuitBoardView.CircuitComp>,
        val magnetElems: List<MagnetFieldView.MagElem>
    )

    data class MechanicsSnapshot(
        val tabIdx: Int,
        val simSpeed: Float
    )

    var optics: OpticsSnapshot? = null
    var electricity: ElectricitySnapshot? = null
    var mechanics: MechanicsSnapshot? = null
}
