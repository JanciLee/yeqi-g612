package local.g612

data class OrientationConfig(val swapSides: Boolean = false, val reverseHeadFoot: Boolean = false)

class ZoneOrientationMapper(val config: OrientationConfig = OrientationConfig()) {
    private fun side(side: Int) = if (config.swapSides) 1 - side else side
    private fun zone(index: Int) = if (config.reverseHeadFoot) 5 - index else index

    fun uiToProtocol(uiSide: Int, uiZoneIndex: Int): Int {
        require(uiSide in 0..1 && uiZoneIndex in 0..5)
        return side(uiSide) * 6 + zone(uiZoneIndex)
    }

    fun uiToProtocol(uiIndex: Int) = uiToProtocol(uiIndex / 6, uiIndex % 6)

    fun protocolToUi(protocolIndex: Int): Pair<Int, Int> {
        require(protocolIndex in 0..11)
        return side(protocolIndex / 6) to zone(protocolIndex % 6)
    }

    fun uiIndex(protocolIndex: Int): Int {
        val (uiSide, uiZone) = protocolToUi(protocolIndex)
        return uiSide * 6 + uiZone
    }

    fun protocolSides(uiSides: Set<Int>) = uiSides.mapTo(mutableSetOf()) { uiToProtocol(it, 0) / 6 }

    fun protocolTargets(uiTargets: Map<Int, Int>) = uiTargets.mapKeys { uiToProtocol(it.key) }

    fun <T> display(values: List<T>): List<T> = values.indices.map { index ->
        values[if (index < 12) uiToProtocol(index) else index]
    }
}
