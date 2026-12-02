package ai.opencode.core.sharing

enum class ThinkingAnimation(val rawValue: String) {
    Shimmer("shimmer"),
    Pixel("pixel"),
    Lightbulb("lightbulb");

    companion object {
        fun of(rawValue: String): ThinkingAnimation = entries.firstOrNull { it.rawValue == rawValue } ?: Shimmer
    }
}
