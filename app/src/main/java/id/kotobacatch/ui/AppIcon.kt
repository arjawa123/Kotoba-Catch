package id.kotobacatch.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp

private const val ICON_PX = 192

/** Ikon aplikasi persis seperti di launcher, termasuk bentuk mask bawaan HP. */
@Composable
fun AppIcon(size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val image = remember {
        val drawable = context.packageManager.getApplicationIcon(context.applicationInfo)
        val bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, ICON_PX, ICON_PX)
        drawable.draw(Canvas(bitmap))
        bitmap.asImageBitmap()
    }
    Image(bitmap = image, contentDescription = null, modifier = modifier.size(size))
}
