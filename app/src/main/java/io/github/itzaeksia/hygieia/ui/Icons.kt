package io.github.itzaeksia.hygieia.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import io.github.itzaeksia.hygieia.medicine.Form

/** Hygieia's own line icons, drawn on a 24 by 24 grid. */
enum class Glyph(private val lines: String) {
    // Upsilon, the first letter of her Greek name.
    HOME("M5 4.5L12 12.5L19 4.5 M12 12.5V20"),
    LIST("M4 6.5H5 M9 6.5H20 M4 12H5 M9 12H20 M4 17.5H5 M9 17.5H20"),
    SETTINGS("M4 7H13 M19 7H20 M4 17H5 M11 17H20 M16 4.5A2.5 2.5 0 1 0 16 9.5A2.5 2.5 0 1 0 16 4.5Z M8 14.5A2.5 2.5 0 1 0 8 19.5A2.5 2.5 0 1 0 8 14.5Z"),
    PLUS("M12 5V19 M5 12H19"),
    BACK("M19 12H5 M11 6L5 12L11 18"),
    CLOSE("M6 6L18 18 M18 6L6 18"),
    CHECK("M5 12.5L10 17.5L19 7"),
    CHEVRON("M9 5.5L15.5 12L9 18.5"),
    LOCK("M5.5 10.5H18.5V20H5.5Z M8.5 10.5V7.5A3.5 3.5 0 0 1 15.5 7.5V10.5 M12 14V16.5"),
    DOWN("M5.5 9L12 15.5L18.5 9"),
    EDIT("M4.5 19.5L5.5 15.5L16 5A2.1 2.1 0 0 1 19 8L8.5 18.5Z M14 7L17 10"),
    PAUSE("M8.5 5.5V18.5 M15.5 5.5V18.5"),
    PLAY("M7.5 5L18.5 12L7.5 19Z"),
    STOP("M12 3.5A8.5 8.5 0 1 0 12 20.5A8.5 8.5 0 1 0 12 3.5Z M6 6L18 18"),
    DELETE("M4.5 6.5H19.5 M9.5 6.5V4H14.5V6.5 M6.5 6.5L7.5 20H16.5L17.5 6.5 M10.5 10.5V16 M13.5 10.5V16"),
    CALENDAR("M4 6H20V20H4Z M4 10.5H20 M8.5 3.5V7.5 M15.5 3.5V7.5"),
    NOTE("M5 4H19V15L14 20H5Z M14 20V15H19 M8.5 8.5H15.5 M8.5 12H12"),
    BELL("M6 16V11A6 6 0 0 1 18 11V16L19.5 18.5H4.5Z M10 21H14 M12 5V3.5"),
    ALARM("M12 6A7 7 0 1 0 12 20A7 7 0 1 0 12 6Z M12 9.5V13L14.5 14.8 M3.5 7L7 4 M20.5 7L17 4"),
    REPEAT("M4.5 11V10A3.5 3.5 0 0 1 8 6.5H19.5 M16.5 3.5L19.5 6.5L16.5 9.5 M19.5 13V14A3.5 3.5 0 0 1 16 17.5H4.5 M7.5 14.5L4.5 17.5L7.5 20.5"),
    CLOCK("M12 3.5A8.5 8.5 0 1 0 12 20.5A8.5 8.5 0 1 0 12 3.5Z M12 7.5V12L15 14"),
    HISTORY("M4.5 12A7.5 7.5 0 1 0 7 6.4L4.5 8.5 M4.5 4.5V8.5H8.5 M12 8V12L14.8 13.8"),
    SOUND("M4 9.5V14.5H7.5L12 18.5V5.5L7.5 9.5Z M15.5 9A4.5 4.5 0 0 1 15.5 15 M18 6.5A8 8 0 0 1 18 17.5"),
    BUZZ("M8 4.5H16V19.5H8Z M4.5 8.5V15.5 M19.5 8.5V15.5"),
    SHIELD("M12 3.5L19.5 6V11.5C19.5 16 16.5 19 12 20.5C7.5 19 4.5 16 4.5 11.5V6Z M9 12L11.2 14.2L15.2 9.8"),
    LOOK("M12 3.5A8.5 8.5 0 1 0 12 20.5C13.5 20.5 13.7 19.3 13 18.3C12.2 17 13 15.5 14.5 15.5H17A3.5 3.5 0 0 0 20.5 12A8.5 8.5 0 0 0 12 3.5Z M8 10.5V10.6 M11.5 7.5V7.6 M15.5 9V9.1"),
    QUESTION("M12 3.5A8.5 8.5 0 1 0 12 20.5A8.5 8.5 0 1 0 12 3.5Z M9.7 9.7A2.3 2.3 0 1 1 12 12.3V13.5 M12 16.4V16.5"),

    PILL("M8.5 19A4.6 4.6 0 0 1 5 11.2L11.2 5A4.6 4.6 0 0 1 19 11.2L12.8 17.4A4.6 4.6 0 0 1 8.5 19Z M8.4 8L16 15"),
    GUMMY("M6.1 8.05A2.5 2.5 0 1 1 9.2 5.57 M14.8 5.57A2.5 2.5 0 1 1 17.9 8.05 M12 5A7.2 7.2 0 1 0 12 19.4A7.2 7.2 0 1 0 12 5Z M9.4 10.8V10.9 M14.6 10.8V10.9 M10 14.6A2.6 2.6 0 0 0 14 14.6"),
    BOTTLE("M9 3.5H15V7L17 9.5V20.5H7V9.5L9 7Z M7 13H17 M7 17H17"),
    INHALER("M7 4H13V11L19.5 13V18.5H11.5L7 11Z M7 7H13"),
    SYRINGE("M17 3.5L20.5 7 M18.7 5.3L16 8 M13 6L18 11L10 19L5 14Z M7.5 16.5L3.5 20.5 M11 11L12.5 12.5"),
    PATCH("M4.5 4.5H19.5V19.5H4.5Z M9 9H15V15H9Z"),
    DROP("M12 3.5C15 7.5 18 10.8 18 14.5A6 6 0 0 1 6 14.5C6 10.8 9 7.5 12 3.5Z M9.5 15A2.6 2.6 0 0 0 12 17.5"),
    TUBE("M7 3.5H17L15.5 16.5H8.5Z M9.5 16.5H14.5V20.5H9.5Z M8 8H16"),
    POWDER("M5.5 8.5H18.5V20.5H5.5Z M4.5 4.5H19.5V8.5H4.5Z M9 13H15 M9 16.5H15"),
    SPRAY("M8 11H16V20.5H8Z M10 11V7.5H14V11 M10 7.5V4H14V7.5 M17.5 4.5L20 3.5 M17.5 6H20.5 M17.5 7.5L20 8.5"),
    LOZENGE("M8.5 4.5H15.5L20 12L15.5 19.5H8.5L4 12Z M10.3 8.5H13.7L15.7 12L13.7 15.5H10.3L8.3 12Z"),
    SUPPOSITORY("M7.5 20.5V11.5C7.5 7 9.5 3.5 12 3.5C14.5 3.5 16.5 7 16.5 11.5V20.5Z M7.5 15.5H16.5"),
    OTHER("M12 3.5L14.5 9.5L20.5 12L14.5 14.5L12 20.5L9.5 14.5L3.5 12L9.5 9.5Z"),
    ;

    val image: ImageVector by lazy {
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = PathParser().parsePathString(lines).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()
    }
}

val Form.glyph: Glyph
    get() = when (this) {
        Form.TABLET, Form.CAPSULE -> Glyph.PILL
        Form.GUMMY -> Glyph.GUMMY
        Form.LIQUID -> Glyph.BOTTLE
        Form.INHALER -> Glyph.INHALER
        Form.INJECTION -> Glyph.SYRINGE
        Form.PATCH -> Glyph.PATCH
        Form.DROPS -> Glyph.DROP
        Form.CREAM -> Glyph.TUBE
        Form.POWDER -> Glyph.POWDER
        Form.SPRAY -> Glyph.SPRAY
        Form.LOZENGE -> Glyph.LOZENGE
        Form.SUPPOSITORY -> Glyph.SUPPOSITORY
        Form.OTHER -> Glyph.OTHER
    }
