package ai.opencode.core.ui

/**
 * Ayu, from [ayu-theme/ayu-colors](https://github.com/ayu-theme/ayu-colors) (`themes/light.yaml`
 * and `themes/dark.yaml`); Mirage is left out. Surfaces and text follow Ayu's own tokens; the
 * swatch accents are the same OKLCH tones the generated themes use (L 0.52 light, 0.78 dark) at
 * Ayu's accent hue.
 */
internal object AyuPalette {
    val ayu = ThemeDefinition(
        id = AppTheme.Ayu,
        title = "Ayu",
        light = ThemeVariant(
            canvas = ThemeRGBA(0.9725, 0.9765, 0.9804), /* #f8f9fa · surface.base */
            canvasWeak = ThemeRGBA(0.9216, 0.9333, 0.9412), /* #ebeef0 · surface.sunk */
            codeBand = ThemeRGBA(0.9216, 0.9333, 0.9412), /* #ebeef0 · surface.sunk */
            userBubble = ThemeRGBA(0.9216, 0.9333, 0.9412), /* #ebeef0 · surface.sunk */
            surfaceStrong = ThemeRGBA(0.8667, 0.8863, 0.9020), /* #dde2e6 */
            text = ThemeRGBA(0.0431, 0.0549, 0.0784), /* #0b0e14 */
            bodyText = ThemeRGBA(0.3608, 0.3804, 0.4000), /* #5c6166 · editor.fg */
            textStrong = ThemeRGBA(0.0078, 0.0392, 0.0706), /* #020a12 */
            textWeak = ThemeRGBA(0.3608, 0.4039, 0.4510), /* #5c6773 */
            textTertiary = ThemeRGBA(0.5098, 0.5569, 0.6235), /* #828e9f · ui.fg */
            border = ThemeRGBA(0.8667, 0.8863, 0.9020), /* #dde2e6 */
            borderStrong = ThemeRGBA(0.7216, 0.7692, 0.8078), /* #b8c4ce */
            accent = ThemeRGBA(0.9490, 0.5922, 0.0941), /* #f29718 · common.accent.tint */
            link = ThemeRGBA(0.1333, 0.6431, 0.9020), /* #22a4e6 · palette.blue */
            syntaxKeyword = ThemeRGBA(0.9804, 0.5216, 0.1961), /* #fa8532 · palette.orange */
            syntaxString = ThemeRGBA(0.5255, 0.7020, 0.0), /* #86b300 · palette.green */
            syntaxNumber = ThemeRGBA(0.6390, 0.4784, 0.8000), /* #a37acc · palette.purple */
            syntaxComment = ThemeRGBA(0.6784, 0.6824, 0.6941), /* #adaeb1 · palette.gray */
            syntaxType = ThemeRGBA(0.1333, 0.6431, 0.9020), /* #22a4e6 · palette.blue */
            diffAddedFill = ThemeRGBA(0.4235, 0.7490, 0.2627, 0.16), /* #6cbf43 · vcs.added */
            diffRemovedFill = ThemeRGBA(1.0, 0.4510, 0.5137, 0.14), /* #ff7383 · vcs.removed */
            glassDiffAddedFill = ThemeRGBA(0.4235, 0.7490, 0.2627, 0.16),
            glassDiffRemovedFill = ThemeRGBA(1.0, 0.4510, 0.5137, 0.14),
            diffAddedText = ThemeRGBA(0.2471, 0.4196, 0.0), /* #3f6b00 */
            diffRemovedText = ThemeRGBA(0.6588, 0.1646, 0.2275), /* #a82a3a */
            swatchCanvas = ThemeRGBA(0.9725, 0.9765, 0.9804), /* #f8f9fa · surface.base */
            swatchRing = ThemeRGBA(0.7216, 0.7692, 0.8078), /* #b8c4ce */
            swatchAccent = ThemeRGBA(0.5302, 0.3948, 0.0), /* #876500 · oklch(0.52 0.12 82deg) */
        ),
        dark = ThemeVariant(
            canvas = ThemeRGBA(0.0510, 0.0627, 0.0902), /* #0d1017 · surface.base */
            canvasWeak = ThemeRGBA(0.0627, 0.0784, 0.1098), /* #10141c · surface.lift */
            codeBand = ThemeRGBA(0.0627, 0.0784, 0.1098), /* #10141c · surface.lift */
            userBubble = ThemeRGBA(0.0784, 0.0941, 0.1294), /* #141821 · ui.panel.bg */
            surfaceStrong = ThemeRGBA(0.1059, 0.1216, 0.1608), /* #1b1f29 · ui.line */
            text = ThemeRGBA(0.7490, 0.7412, 0.7137), /* #bfbdb6 · editor.fg */
            bodyText = ThemeRGBA(0.7098, 0.7020, 0.6745), /* #b5b3ac */
            textStrong = ThemeRGBA(0.9882, 0.9725, 0.9255), /* #fcf8ec */
            textWeak = ThemeRGBA(0.5412, 0.5412, 0.5176), /* #8a8a84 */
            textTertiary = ThemeRGBA(0.4353, 0.4353, 0.4118), /* #6f6f69 */
            border = ThemeRGBA(0.1647, 0.1882, 0.2353), /* #2a303c */
            borderStrong = ThemeRGBA(0.2275, 0.2588, 0.3060), /* #3a424e */
            accent = ThemeRGBA(0.9020, 0.7059, 0.3137), /* #e6b450 · common.accent.tint */
            link = ThemeRGBA(0.3490, 0.7608, 1.0), /* #59c2ff · palette.blue */
            syntaxKeyword = ThemeRGBA(1.0, 0.5608, 0.2510), /* #ff8f40 · palette.orange */
            syntaxString = ThemeRGBA(0.6667, 0.8510, 0.2980), /* #aad94c · palette.green */
            syntaxNumber = ThemeRGBA(0.8235, 0.6510, 1.0), /* #d2a6ff · palette.purple */
            syntaxComment = ThemeRGBA(0.3529, 0.4000, 0.4510), /* #5a6673 · palette.gray */
            syntaxType = ThemeRGBA(0.3490, 0.7608, 1.0), /* #59c2ff · palette.blue */
            diffAddedFill = ThemeRGBA(0.4392, 0.7490, 0.3373, 0.16), /* #70bf56 · vcs.added */
            diffRemovedFill = ThemeRGBA(0.9490, 0.4275, 0.4706, 0.14), /* #f26d78 · vcs.removed */
            glassDiffAddedFill = ThemeRGBA(0.4392, 0.7490, 0.3373, 0.16),
            glassDiffRemovedFill = ThemeRGBA(0.9490, 0.4275, 0.4706, 0.14),
            diffAddedText = ThemeRGBA(0.6667, 0.8510, 0.2980), /* #aad94c */
            diffRemovedText = ThemeRGBA(0.9412, 0.4431, 0.4706), /* #f07178 */
            swatchCanvas = ThemeRGBA(0.0510, 0.0627, 0.0902), /* #0d1017 · surface.base */
            swatchRing = ThemeRGBA(0.2275, 0.2588, 0.3060), /* #3a424e */
            swatchAccent = ThemeRGBA(0.8741, 0.7110, 0.3139), /* #dfb550 · oklch(0.78 0.125 82deg) */
        ),
    )
}
