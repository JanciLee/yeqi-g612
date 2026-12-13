package local.g612.protocol

enum class Kind { LEFT, RIGHT, SETTINGS }
data class Frame(val kind: Kind, val values: List<Int>)

class Frames {
    private var tail = byteArrayOf()

    fun accept(chunk: ByteArray): List<Frame> = buildList {
        val bytes = tail + chunk
        fun unsigned(index: Int) = bytes[index].toInt() and 255
        fun word(index: Int) = unsigned(index) * 256 + unsigned(index + 1)
        var offset = 0
        while (offset + 1 < bytes.size) {
            val kind = when (word(offset)) {
                0xAA01 -> Kind.LEFT
                0xAA02 -> Kind.RIGHT
                0x5555 -> Kind.SETTINGS
                else -> { offset++; continue }
            }
            val settings = kind == Kind.SETTINGS
            val end = offset + if (settings) 37 else 18
            if (end > bytes.size) break
            val start = if (settings) offset + 2 else offset
            if (word(end - 2) != 0xBBBB || word(end - 4) != (start until end - 4).sumOf(::unsigned)) {
                offset++
                continue
            }
            val values = List(if (settings) 15 else 6) { word(offset + 2 + 2 * it) }
            add(Frame(kind, if (settings) values + unsigned(offset + 32) else values))
            offset = end
        }
        tail = bytes.copyOfRange(offset, bytes.size)
    }
}

data class Step(val zone: Int, val delta: Int) {
    init { require(zone in 0..11 && (delta == 500 || delta == -500)) }
    fun encode(): ByteArray {
        val side = if (zone < 6) "L" else "R"
        val action = if (delta > 0) "A" else "S"
        return "$side$action${zone % 6}".toByteArray(Charsets.US_ASCII)
    }
}
