package win.lorin.tvremote

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.net.Inet4Address
import java.net.NetworkInterface

/** The TV screen that says how to connect a phone. */
class MainActivity : Activity() {
    private lateinit var heading: TextView
    private lateinit var code: ImageView
    private lateinit var address: TextView
    private lateinit var detail: TextView
    private lateinit var settings: Button
    private var shownLink: String? = null
    private val mouse by lazy { WindowMouse(this) }
    private val refresh = object : Runnable {
        override fun run() {
            update()
            address.postDelayed(this, 1_000) // the PIN changes after each pairing
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        heading = text(24f)
        code = ImageView(this)
        address = text(30f)
        detail = text(24f)
        heading.setTextColor(Look.title)
        settings = Look.button(this, "Open accessibility settings", Look.Key.YELLOW, ::openSettings)
        val browser = Look.button(this, "Open browser", Look.Key.GREEN) { Opener(this).openStartPage() }
        val forget = Look.button(this, "Forget paired phones", Look.Key.PLAIN) {
            Store.pairing(this).forgetAll()
            RemoteService.running?.disconnectAll()
            Toast.makeText(this, "All phones forgotten", Toast.LENGTH_SHORT).show()
        }
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val buttons = LinearLayout(this).apply {
            addView(browser)
            addView(forget, LinearLayout.LayoutParams(wrap, wrap).apply { leftMargin = 24 })
        }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(Look.background)
                for (view in listOf(heading, code, address, detail, settings, buttons)) {
                    addView(view, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = 24 })
                }
            },
        )
    }

    override fun onResume() {
        super.onResume()
        refresh.run()
        Store.pairing(this).showing = true
        WindowMouse.current = mouse
    }

    override fun onPause() {
        address.removeCallbacks(refresh)
        Store.pairing(this).showing = false
        if (WindowMouse.current === mouse) WindowMouse.current = null
        super.onPause()
    }

    private fun update() {
        if (RemoteService.running == null) {
            heading.text = "One step left"
            address.text = "Turn on TV Remote"
            detail.text = "Settings › Accessibility › TV Remote. This lets it show the cursor and tap for you."
            settings.visibility = View.VISIBLE
            showCode(null)
        } else {
            val link = localAddress()?.let { "http://$it:${Store.PORT}" }
            val pin = Store.pairing(this).pin
            heading.text = "Scan with your phone"
            address.text = link ?: "Connect the TV to your network"
            detail.text = "PIN  $pin"
            settings.visibility = View.GONE
            // The part after # stays in the phone's browser; the page uses it to pair.
            showCode(link?.let { "$it/#$pin" })
        }
    }

    private fun showCode(link: String?) {
        if (link == shownLink) return
        shownLink = link
        code.visibility = if (link == null) View.GONE else View.VISIBLE
        if (link == null) return
        val dots = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, CODE_PX, CODE_PX)
        val pixels = IntArray(CODE_PX * CODE_PX) {
            if (dots[it % CODE_PX, it / CODE_PX]) Color.BLACK else Color.WHITE
        }
        code.setImageBitmap(Bitmap.createBitmap(pixels, CODE_PX, CODE_PX, Bitmap.Config.ARGB_8888))
    }

    private fun openSettings() {
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Open Settings › Accessibility on the TV", Toast.LENGTH_LONG).show()
        }
    }

    private fun localAddress(): String? = NetworkInterface.getNetworkInterfaces().asSequence()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses.asSequence() }
        .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
        ?.hostAddress

    private fun text(size: Float) = TextView(this).apply {
        textSize = size
        setTextColor(Look.text)
        gravity = Gravity.CENTER
    }

    private companion object {
        const val CODE_PX = 420
    }
}
