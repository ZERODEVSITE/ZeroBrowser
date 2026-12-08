package com.zerodev.zerobrowser.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** مجموعة أيقونات محلية (خطّية) مضمّنة في التطبيق — لا تعتمد على أي مكتبة أيقونات خارجية ولا على الإيموجي. */
private fun ic(name: String, mirror: Boolean, vararg paths: String): ImageVector {
    val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror)
    for (d in paths) b.addPath(PathParser().parsePathString(d).toNodes(), fill = null, stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    return b.build()
}

object Ico {
    val ArrowBack: ImageVector by lazy { ic("ArrowBack", true,
        "M19 12H5M11 6L5 12L11 18") }
    val ArrowForward: ImageVector by lazy { ic("ArrowForward", true,
        "M5 12H19M13 6L19 12L13 18") }
    val Close: ImageVector by lazy { ic("Close", false,
        "M6 6L18 18M18 6L6 18") }
    val Add: ImageVector by lazy { ic("Add", false,
        "M12 5V19M5 12H19") }
    val Remove: ImageVector by lazy { ic("Remove", false,
        "M5 12H19") }
    val Check: ImageVector by lazy { ic("Check", false,
        "M5 12.5L10 17.5L19 7") }
    val Menu: ImageVector by lazy { ic("Menu", false,
        "M4 7H20M4 12H20M4 17H20") }
    val KeyboardArrowUp: ImageVector by lazy { ic("KeyboardArrowUp", false,
        "M6 15L12 9L18 15") }
    val KeyboardArrowDown: ImageVector by lazy { ic("KeyboardArrowDown", false,
        "M6 9L12 15L18 9") }
    val Search: ImageVector by lazy { ic("Search", false,
        "M11 4.5A6.5 6.5 0 1 1 11 17.5A6.5 6.5 0 1 1 11 4.5ZM16 16L20.5 20.5") }
    val Home: ImageVector by lazy { ic("Home", false,
        "M4 11.5L12 4.5L20 11.5M6 10V20H10V15H14V20H18V10") }
    val Lock: ImageVector by lazy { ic("Lock", false,
        "M6 11H18A1 1 0 0 1 19 12V19A1 1 0 0 1 18 20H6A1 1 0 0 1 5 19V12A1 1 0 0 1 6 11Z",
        "M8 11V8A4 4 0 0 1 16 8V11",
        "M12 15V16.5") }
    val Info: ImageVector by lazy { ic("Info", false,
        "M12 3A9 9 0 1 1 12 21A9 9 0 1 1 12 3Z",
        "M12 11V16M12 8H12.01") }
    val Warning: ImageVector by lazy { ic("Warning", false,
        "M12 4L21 19.5H3Z",
        "M12 10V14M12 16.8H12.01") }
    val Refresh: ImageVector by lazy { ic("Refresh", false,
        "M21 12A9 9 0 1 1 12 3C14.52 3 16.93 4 18.74 5.74L21 8",
        "M21 3V8H16") }
    val Star: ImageVector by lazy { ic("Star", false,
        "M12 3.5L14.6 9L20.5 9.7L16.1 13.8L17.3 19.7L12 16.7L6.7 19.7L7.9 13.8L3.5 9.7L9.4 9Z") }
    val Bookmarks: ImageVector by lazy { ic("Bookmarks", false,
        "M7 4H17V20L12 16L7 20Z") }
    val History: ImageVector by lazy { ic("History", false,
        "M3 12A9 9 0 1 0 12 3C9.48 3 7.07 4 5.26 5.74L3 8",
        "M3 3V8H8",
        "M12 7V12L16 14") }
    val Download: ImageVector by lazy { ic("Download", false,
        "M12 4V15M7 10.5L12 15.5L17 10.5M5 20H19") }
    val Upload: ImageVector by lazy { ic("Upload", false,
        "M12 16V5M7 9.5L12 4.5L17 9.5M5 20H19") }
    val Share: ImageVector by lazy { ic("Share", false,
        "M18 2.5A2.5 2.5 0 1 1 18 7.5A2.5 2.5 0 1 1 18 2.5Z",
        "M6 9.5A2.5 2.5 0 1 1 6 14.5A2.5 2.5 0 1 1 6 9.5Z",
        "M18 16.5A2.5 2.5 0 1 1 18 21.5A2.5 2.5 0 1 1 18 16.5Z",
        "M8.2 10.8L15.8 6.7M8.2 13.2L15.8 17.3") }
    val Delete: ImageVector by lazy { ic("Delete", false,
        "M4 7H20M9 7V4H15V7M6 7L7 20H17L18 7M10 11V16M14 11V16") }
    val Edit: ImageVector by lazy { ic("Edit", false,
        "M4 20L5 15.5L16 4.5L19.5 8L8.5 19Z",
        "M14 6.5L17.5 10") }
    val Settings: ImageVector by lazy { ic("Settings", false,
        "M10.65 5.23 L10.99 2.86 L13.01 2.86 L13.35 5.23 L15.83 6.26 L17.75 4.82 L19.18 6.25 L17.74 8.17 L18.77 10.65 L21.14 10.99 L21.14 13.01 L18.77 13.35 L17.74 15.83 L19.18 17.75 L17.75 19.18 L15.83 17.74 L13.35 18.77 L13.01 21.14 L10.99 21.14 L10.65 18.77 L8.17 17.74 L6.25 19.18 L4.82 17.75 L6.26 15.83 L5.23 13.35 L2.86 13.01 L2.86 10.99 L5.23 10.65 L6.26 8.17 L4.82 6.25 L6.25 4.82 L8.17 6.26Z",
        "M12 9A3 3 0 1 1 12 15A3 3 0 1 1 12 9Z") }
    val Public: ImageVector by lazy { ic("Public", false,
        "M12 3A9 9 0 1 1 12 21A9 9 0 1 1 12 3Z",
        "M3 12H21",
        "M12 3C15.5 6.5 15.5 17.5 12 21C8.5 17.5 8.5 6.5 12 3Z") }
    val Language: ImageVector by lazy { ic("Language", false,
        "M12 3A9 9 0 1 1 12 21A9 9 0 1 1 12 3Z",
        "M3 12H21",
        "M12 3C15.5 6.5 15.5 17.5 12 21C8.5 17.5 8.5 6.5 12 3Z") }
    val Shield: ImageVector by lazy { ic("Shield", false,
        "M12 3L19.5 6V12C19.5 16.5 16.5 19.8 12 21C7.5 19.8 4.5 16.5 4.5 12V6Z") }
    val Security: ImageVector by lazy { ic("Security", false,
        "M12 3L19.5 6V12C19.5 16.5 16.5 19.8 12 21C7.5 19.8 4.5 16.5 4.5 12V6Z",
        "M8.8 12L11 14.2L15.4 9.8") }
    val Dashboard: ImageVector by lazy { ic("Dashboard", false,
        "M4 4H10V11H4Z",
        "M14 4H20V8H14Z",
        "M14 12H20V20H14Z",
        "M4 15H10V20H4Z") }
    val Description: ImageVector by lazy { ic("Description", false,
        "M7 3H14L19 8V21H7Z",
        "M14 3V8H19",
        "M10 13H16M10 17H16") }
    val PictureAsPdf: ImageVector by lazy { ic("PictureAsPdf", false,
        "M7 9V3H17V9",
        "M7 17H5A1 1 0 0 1 4 16V10A1 1 0 0 1 5 9H19A1 1 0 0 1 20 10V16A1 1 0 0 1 19 17H17",
        "M7 14H17V21H7Z") }
    val Print: ImageVector by lazy { ic("Print", false,
        "M7 9V3H17V9",
        "M7 17H5A1 1 0 0 1 4 16V10A1 1 0 0 1 5 9H19A1 1 0 0 1 20 10V16A1 1 0 0 1 19 17H17",
        "M7 14H17V21H7Z") }
    val VpnKey: ImageVector by lazy { ic("VpnKey", false,
        "M8 11.5A3.5 3.5 0 1 1 8 18.5A3.5 3.5 0 1 1 8 11.5Z",
        "M10.5 12.5L20 3M17 6L20 9M14 9L16.5 11.5") }
    val Extension: ImageVector by lazy { ic("Extension", false,
        "M12 3L20 7.5V16.5L12 21L4 16.5V7.5Z",
        "M4 7.5L12 12L20 7.5M12 12V21") }
    val Folder: ImageVector by lazy { ic("Folder", false,
        "M3 7A1 1 0 0 1 4 6H9L11 8.5H20A1 1 0 0 1 21 9.5V18A1 1 0 0 1 20 19H4A1 1 0 0 1 3 18Z") }
    val Code: ImageVector by lazy { ic("Code", false,
        "M8 7L3 12L8 17M16 7L21 12L16 17M14 5L10 19") }
    val Computer: ImageVector by lazy { ic("Computer", false,
        "M4 5H20A1 1 0 0 1 21 6V15A1 1 0 0 1 20 16H4A1 1 0 0 1 3 15V6A1 1 0 0 1 4 5Z",
        "M8 20H16M12 16V20") }
    val Cast: ImageVector by lazy { ic("Cast", false,
        "M3 8V6A1 1 0 0 1 4 5H20A1 1 0 0 1 21 6V18A1 1 0 0 1 20 19H14",
        "M3 12A7 7 0 0 1 10 19",
        "M3 16A3 3 0 0 1 6 19",
        "M3 19.5H3.01") }
    val Block: ImageVector by lazy { ic("Block", false,
        "M12 3A9 9 0 1 1 12 21A9 9 0 1 1 12 3Z",
        "M5.6 5.6L18.4 18.4") }
    val Backup: ImageVector by lazy { ic("Backup", false,
        "M7 18H17.5A4 4 0 0 0 17.5 10A6 6 0 0 0 6.2 11.3A3.5 3.5 0 0 0 7 18Z",
        "M12 17V11M9 13.5L12 10.5L15 13.5") }
    val CloudOff: ImageVector by lazy { ic("CloudOff", false,
        "M7 18H17.5A4 4 0 0 0 17.5 10A6 6 0 0 0 6.2 11.3A3.5 3.5 0 0 0 7 18Z",
        "M3.5 3.5L20.5 20.5") }
    val Sync: ImageVector by lazy { ic("Sync", false,
        "M20 11A8 8 0 0 0 6 6.5L4 9",
        "M4 4V9H9",
        "M4 13A8 8 0 0 0 18 17.5L20 15",
        "M20 20V15H15") }
    val Palette: ImageVector by lazy { ic("Palette", false,
        "M12 3A9 9 0 1 0 12 21A2 2 0 0 0 13.5 17.6A2 2 0 0 1 15 14H17A4 4 0 0 0 21 10A9 9 0 0 0 12 3Z",
        "M7.5 11H7.51M9.5 7.5H9.51M14.5 7.5H14.51") }
    val Mic: ImageVector by lazy { ic("Mic", false,
        "M12 3A3 3 0 0 0 9 6V12A3 3 0 0 0 15 12V6A3 3 0 0 0 12 3Z",
        "M5.5 11A6.5 6.5 0 0 0 18.5 11",
        "M12 17.5V21M9 21H15") }
    val AutoAwesome: ImageVector by lazy { ic("AutoAwesome", false,
        "M12 3L14 10L21 12L14 14L12 21L10 14L3 12L10 10Z") }
    val Translate: ImageVector by lazy { ic("Translate", false,
        "M4 6H14M9 4V6",
        "M6 6C6.5 10 9 13 13 15",
        "M12 6C11 10 8.5 13 4.5 15",
        "M13 20L17 10L21 20M14.5 17H19.5") }
    val Tab: ImageVector by lazy { ic("Tab", false,
        "M4 5H20A1 1 0 0 1 21 6V18A1 1 0 0 1 20 19H4A1 1 0 0 1 3 18V6A1 1 0 0 1 4 5Z",
        "M3 9H21") }
    val QrCode: ImageVector by lazy { ic("QrCode", false,
        "M4 4H10V10H4Z",
        "M14 4H20V10H14Z",
        "M4 14H10V20H4Z",
        "M14 14H16.5V16.5H14Z",
        "M18 14H20M14 20H16",
        "M18 18H20V20H18Z") }
    val QrCodeScanner: ImageVector by lazy { ic("QrCodeScanner", false,
        "M4 8V5A1 1 0 0 1 5 4H8",
        "M16 4H19A1 1 0 0 1 20 5V8",
        "M20 16V19A1 1 0 0 1 19 20H16",
        "M8 20H5A1 1 0 0 1 4 19V16",
        "M4 12H20") }
    val FindInPage: ImageVector by lazy { ic("FindInPage", false,
        "M14 8A4 4 0 1 1 14 16A4 4 0 1 1 14 8Z",
        "M17 15L20.5 18.5",
        "M4 6H20M4 11H8M4 16H8") }
    val PlayArrow: ImageVector by lazy { ic("PlayArrow", false,
        "M7 4.5L19 12L7 19.5Z") }
    val Pause: ImageVector by lazy { ic("Pause", false,
        "M8 5V19M16 5V19") }
    val Copy: ImageVector by lazy { ic("Copy", false,
        "M9 9H19A1 1 0 0 1 20 10V20A1 1 0 0 1 19 21H9A1 1 0 0 1 8 20V10A1 1 0 0 1 9 9Z",
        "M16 9V5A1 1 0 0 0 15 4H5A1 1 0 0 0 4 5V15A1 1 0 0 0 5 16H8") }
    val External: ImageVector by lazy { ic("External", false,
        "M14 4H20V10M20 4L11 13",
        "M18 14V19A1 1 0 0 1 17 20H5A1 1 0 0 1 4 19V7A1 1 0 0 1 5 6H10") }
    val Fullscreen: ImageVector by lazy { ic("Fullscreen", false,
        "M4 9V4H9M15 4H20V9M20 15V20H15M9 20H4V15") }
    val TextSize: ImageVector by lazy { ic("TextSize", false,
        "M3 19L8 6L13 19M4.8 15H11.2",
        "M15 12H21M18 12V19") }
    val Moon: ImageVector by lazy { ic("Moon", false,
        "M20 14A8 8 0 1 1 10 4A6.5 6.5 0 0 0 20 14Z") }
    val AddToHome: ImageVector by lazy { ic("AddToHome", false,
        "M5 4H19A1 1 0 0 1 20 5V19A1 1 0 0 1 19 20H5A1 1 0 0 1 4 19V5A1 1 0 0 1 5 4Z",
        "M12 8V16M8 12H16") }
    val Undo: ImageVector by lazy { ic("Undo", false,
        "M9 14L4 9L9 4",
        "M4 9H15A5 5 0 0 1 15 19H11") }
    val Incognito: ImageVector by lazy { ic("Incognito", false,
        "M3 11H21",
        "M6 11L8 4H16L18 11",
        "M7.5 20A3 3 0 1 1 7.5 14A3 3 0 0 1 7.5 20Z",
        "M16.5 20A3 3 0 1 1 16.5 14A3 3 0 0 1 16.5 20Z",
        "M10.5 17H13.5") }
    val Bolt: ImageVector by lazy { ic("Bolt", false,
        "M13 3L5 13.5H11L10 21L19 10H13Z") }
    val Link: ImageVector by lazy { ic("Link", false,
        "M10 14A4 4 0 0 0 15.7 14.3L19 11A4 4 0 0 0 13.3 5.3L12 6.6",
        "M14 10A4 4 0 0 0 8.3 9.7L5 13A4 4 0 0 0 10.7 18.7L12 17.4") }
    val SavePage: ImageVector by lazy { ic("SavePage", false,
        "M7 3H14L19 8V21H7Z",
        "M14 3V8H19",
        "M12 11.5V17M9.5 14.5L12 17L14.5 14.5") }
}
