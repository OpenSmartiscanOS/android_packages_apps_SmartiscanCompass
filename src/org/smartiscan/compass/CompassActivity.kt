package org.smartiscan.compass

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.app.Activity
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.hardware.SensorManager
import android.location.LocationManager
import android.os.Bundle
import android.view.WindowInsets
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import org.smartiscan.sdk.theme.ThemeInfo
import org.smartiscan.sdk.theme.ThemeManager
import org.smartiscan.ui.app.AlertDialog
import org.smartiscan.ui.widget.TipToast

class CompassActivity : Activity(), ThemeManager.ThemeListener {
    private val prefs by lazy { getSharedPreferences("compass", MODE_PRIVATE) }
    private val themes by lazy { ThemeManager.from(this) }
    private lateinit var screen: CompassPage
    private lateinit var sensors: CompassSensors
    private lateinit var fixes: ForegroundLocation
    private var inFront = false
    private var light = false
    private var interference = false
    private var dialog: AlertDialog? = null
    private var automatic = false
    private var toast: TipToast? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        light = prefs.getBoolean("light", false)
        screen = CompassPage(this, themes)
        sensors = CompassSensors(getSystemService(SENSOR_SERVICE) as SensorManager, screen::render, ::onInterference)
        fixes = ForegroundLocation(getSystemService(LOCATION_SERVICE) as LocationManager, screen::location)
        screen.info.setOnClickListener { calibrate(false) }
        screen.position.setOnClickListener { if (inFront && allowed()) fixes.refresh() }
        screen.light.setOnClickListener {
            light = !light
            prefs.edit().putBoolean("light", light).apply()
            applyLight()
            toast?.cancel()
            val message = getString(if (light) R.string.light_on else R.string.light_off)
            toast = TipToast.makeText(this, message, TipToast.DURATION_SHORT, TipToast.STYLE_STANDARD)
            toast?.show(this)
        }
        themes.addListener(mainExecutor, this)
        screen.restyle(light)
        setContentView(screen)
    }

    override fun onThemeChanged(theme: ThemeInfo) {
        if (isDestroyed) return
        screen.restyle(light)
        if (dialog?.isShowing == true) {
            val wasAutomatic = automatic
            dialog?.setOnDismissListener(null)
            dialog?.dismiss()
            dialog = null
            calibrate(wasAutomatic)
        }
    }

    private fun allowed() = checkSelfPermission(ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED ||
        checkSelfPermission(ACCESS_FINE_LOCATION) == PERMISSION_GRANTED

    private fun updatePosition() {
        val granted = allowed()
        screen.showPosition(granted)
        if (inFront && granted) fixes.refresh() else fixes.stop()
    }

    private fun askOnce() {
        if (!inFront || allowed() || prefs.getBoolean("requested", false) || isFinishing) return
        prefs.edit().putBoolean("requested", true).apply()
        requestPermissions(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION), 49)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 49 && inFront) updatePosition()
    }

    private fun applyLight() {
        if (light && inFront) window.addFlags(FLAG_KEEP_SCREEN_ON) else window.clearFlags(FLAG_KEEP_SCREEN_ON)
        screen.setLight(light)
    }

    override fun onResume() {
        super.onResume()
        inFront = true
        applyLight()
        updatePosition()
        sensors.start()
        if (!prefs.getBoolean("introduced", false)) {
            calibrate(false)
            prefs.edit().putBoolean("introduced", true).apply()
        } else if (dialog == null) askOnce()
    }

    override fun onPause() {
        inFront = false
        toast?.cancel()
        sensors.stop()
        fixes.stop()
        window.clearFlags(FLAG_KEEP_SCREEN_ON)
        interference = false
        if (automatic) dialog?.dismiss()
        super.onPause()
    }

    override fun onDestroy() {
        themes.removeListener(this)
        toast?.cancel()
        dialog?.setOnDismissListener(null)
        dialog?.dismiss()
        super.onDestroy()
    }

    private fun onInterference(low: Boolean) {
        if (!inFront || low == interference) return
        interference = low
        if (low) calibrate(true) else if (automatic) dialog?.dismiss()
    }

    private fun calibrate(fromSensor: Boolean) {
        if (isFinishing || isDestroyed || dialog?.isShowing == true) return
        automatic = fromSensor
        dialog = AlertDialog.Builder(this)
            .setTitle(R.string.calibrate)
            .setView(screen.calibrationContent())
            .setPositiveButton(R.string.done, null)
            .setOnDismissListener { closed ->
                if (dialog === closed) {
                    dialog = null
                    automatic = false
                    askOnce()
                }
            }.show().also { prompt ->
                // Center over the content extending beneath the gesture handle, as on A11.
                val insets = windowManager.currentWindowMetrics.windowInsets
                val gesture = insets.getInsets(WindowInsets.Type.navigationBars()).bottom -
                    insets.getInsets(WindowInsets.Type.tappableElement()).bottom
                prompt.window?.let { w ->
                    w.attributes = w.attributes.apply { y = gesture.coerceAtLeast(0) / 2 }
                }
            }
    }
}
