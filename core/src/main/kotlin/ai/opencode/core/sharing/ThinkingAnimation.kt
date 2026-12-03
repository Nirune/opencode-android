package ai.opencode.core.sharing

enum class ThinkingAnimation(val rawValue: String) {
    Shimmer("shimmer"),
    Pixel("pixel"),
    Lightbulb("lightbulb"),
    Brain("brain"),
    Star("star"),
    Spark("spark");

    companion object {
        fun of(rawValue: String): ThinkingAnimation = entries.firstOrNull { it.rawValue == rawValue } ?: Shimmer
    }
}
