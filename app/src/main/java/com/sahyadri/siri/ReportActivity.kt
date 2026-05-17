package com.sahyadri.siri

import android.Manifest
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class ReportActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    // GPS
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var currentLat: Double = 17.9307  // default: Sahyadri center
    private var currentLng: Double = 73.6477
    private var locationCaptured: Boolean = false

    // Permission request code
    private val LOCATION_PERMISSION_REQUEST = 1001

    // Known Sahyadri locations (fallback)
    private val locationCoordinates = mapOf(
        "koyna river, patan"        to Pair(17.3833, 73.7500),
        "venna lake, mahabaleshwar" to Pair(17.9237, 73.6586),
        "krishna river, wai"        to Pair(17.9550, 73.8800),
        "savitri river, poladpur"   to Pair(18.2833, 73.3167),
        "ulhas river, karjat"       to Pair(18.9167, 73.3167),
        "kundalika river, roha"     to Pair(18.4333, 73.1167),
        "bhima river, khandala"     to Pair(18.7667, 73.3833),
        "tarali river, karad"       to Pair(17.2833, 74.1833),
        "koyna river"               to Pair(17.3833, 73.7500),
        "venna lake"                to Pair(17.9237, 73.6586),
        "krishna river"             to Pair(17.9550, 73.8800),
        "savitri river"             to Pair(18.2833, 73.3167),
        "ulhas river"               to Pair(18.9167, 73.3167),
        "kundalika river"           to Pair(18.4333, 73.1167),
        "bhima river"               to Pair(18.7667, 73.3833),
        "tarali river"              to Pair(17.2833, 74.1833)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_report)

        // Init GPS client
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        // Find views
        val etLocation     = findViewById<EditText>(R.id.etLocation)
        val seekClarity    = findViewById<SeekBar>(R.id.seekClarity)
        val tvClarityValue = findViewById<TextView>(R.id.tvClarityValue)
        val rgFlow         = findViewById<RadioGroup>(R.id.rgFlow)
        val rgSmell        = findViewById<RadioGroup>(R.id.rgSmell)
        val btnSubmit      = findViewById<Button>(R.id.btnSubmit)
        val btnBack        = findViewById<Button>(R.id.btnBack)
        val btnGetLocation = findViewById<Button>(R.id.btnGetLocation)
        val tvGpsStatus    = findViewById<TextView>(R.id.tvGpsStatus)

        // ── Clarity slider ────────────────────────────
        seekClarity.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    seekBar: SeekBar, progress: Int, fromUser: Boolean
                ) {
                    val value = progress + 1
                    tvClarityValue.text = "Clarity: $value / 5"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            }
        )

        // ── GPS Button ────────────────────────────────
        btnGetLocation.setOnClickListener {
            checkLocationPermissionAndGet(etLocation, tvGpsStatus, btnGetLocation)
        }

        // ── Submit Button ─────────────────────────────
        btnSubmit.setOnClickListener {
            val location = etLocation.text.toString().trim()

            if (location.isEmpty()) {
                etLocation.error = "Please enter a location name"
                return@setOnClickListener
            }

            val clarity = seekClarity.progress + 1

            val flow = if (rgFlow.checkedRadioButtonId == R.id.rbFlowHigh)
                "High" else "Low"

            val smell = when (rgSmell.checkedRadioButtonId) {
                R.id.rbSmellNone     -> "None"
                R.id.rbSmellModerate -> "Moderate"
                else                 -> "Bad"
            }

            // Water health score (weighted as per PRD)
            // Clarity has highest weight (60%)
            // Smell contributes 25%, Flow 15%
            val clarityScore = clarity * 0.6
            val smellScore   = when (smell) {
                "None"     -> 5 * 0.25
                "Moderate" -> 3 * 0.25
                else       -> 1 * 0.25
            }
            val flowScore = if (flow == "High") 5 * 0.15 else 2 * 0.15
            val totalScore = clarityScore + smellScore + flowScore

            val status = when {
                totalScore >= 3.5 -> "Clean"
                totalScore >= 2.0 -> "Moderate"
                else              -> "Polluted"
            }

            // Use GPS coords if captured, else look up known locations
            val finalLat: Double
            val finalLng: Double

            if (locationCaptured) {
                finalLat = currentLat
                finalLng = currentLng
            } else {
                val coords = locationCoordinates[location.lowercase()]
                finalLat = coords?.first  ?: 17.9307
                finalLng = coords?.second ?: 73.6477
            }

            btnSubmit.isEnabled = false
            btnSubmit.text = "Saving..."

            val report = hashMapOf(
                "location"      to location,
                "clarity"       to clarity,
                "flow"          to flow,
                "smell"         to smell,
                "status"        to status,
                "healthScore"   to totalScore,
                "timestamp"     to System.currentTimeMillis(),
                "latitude"      to finalLat,
                "longitude"     to finalLng,
                "gpsUsed"       to locationCaptured
            )

            db.collection("waterReports")
                .add(report)
                .addOnSuccessListener {
                    val gpsNote = if (locationCaptured)
                        "📍 Real GPS location used!" else "📍 Known location used"
                    Toast.makeText(
                        this,
                        "✅ Report saved!\n$location\nStatus: $status\n$gpsNote",
                        Toast.LENGTH_LONG
                    ).show()
                    btnSubmit.isEnabled = true
                    btnSubmit.text = "✅ Submit Report"
                    finish()
                }
                .addOnFailureListener { e ->
                    Toast.makeText(
                        this,
                        "❌ Failed: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                    btnSubmit.isEnabled = true
                    btnSubmit.text = "✅ Submit Report"
                }
        }

        // ── Back Button ───────────────────────────────
        btnBack.setOnClickListener { finish() }
    }

    // ── CHECK PERMISSION & GET LOCATION ───────────────
    private fun checkLocationPermissionAndGet(
        etLocation: EditText,
        tvGpsStatus: TextView,
        btnGetLocation: Button
    ) {
        when {
            // Permission already granted
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED -> {
                getLocation(etLocation, tvGpsStatus, btnGetLocation)
            }

            // Should show explanation
            ActivityCompat.shouldShowRequestPermissionRationale(
                this, Manifest.permission.ACCESS_FINE_LOCATION
            ) -> {
                Toast.makeText(
                    this,
                    "📍 Location permission needed to auto-fill your position",
                    Toast.LENGTH_LONG
                ).show()
                requestLocationPermission()
            }

            // Request permission
            else -> requestLocationPermission()
        }
    }

    private fun requestLocationPermission() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ),
            LOCATION_PERMISSION_REQUEST
        )
    }

    // ── HANDLE PERMISSION RESULT ──────────────────────
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        val etLocation     = findViewById<EditText>(R.id.etLocation)
        val tvGpsStatus    = findViewById<TextView>(R.id.tvGpsStatus)
        val btnGetLocation = findViewById<Button>(R.id.btnGetLocation)

        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Permission granted!
                getLocation(etLocation, tvGpsStatus, btnGetLocation)
            } else {
                // Permission denied
                tvGpsStatus.text = "❌ Permission denied. Enter location manually."
                Toast.makeText(
                    this,
                    "Location permission denied. Please type location manually.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // ── GET ACTUAL LOCATION ───────────────────────────
    private fun getLocation(
        etLocation: EditText,
        tvGpsStatus: TextView,
        btnGetLocation: Button
    ) {
        tvGpsStatus.text = "⏳ Getting your location..."
        btnGetLocation.isEnabled = false
        btnGetLocation.text = "Getting location..."

        if (ActivityCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        // Get current location
        fusedLocationClient.getCurrentLocation(
            Priority.PRIORITY_HIGH_ACCURACY, null
        ).addOnSuccessListener { location ->
            if (location != null) {
                currentLat = location.latitude
                currentLng = location.longitude
                locationCaptured = true

                // Try to get address from coordinates
                tryGetAddress(
                    location.latitude,
                    location.longitude,
                    etLocation,
                    tvGpsStatus,
                    btnGetLocation
                )
            } else {
                // Location was null — try last known
                fusedLocationClient.lastLocation
                    .addOnSuccessListener { lastLoc ->
                        if (lastLoc != null) {
                            currentLat = lastLoc.latitude
                            currentLng = lastLoc.longitude
                            locationCaptured = true
                            tryGetAddress(
                                lastLoc.latitude,
                                lastLoc.longitude,
                                etLocation,
                                tvGpsStatus,
                                btnGetLocation
                            )
                        } else {
                            tvGpsStatus.text =
                                "⚠️ Could not get location. Enter manually."
                            btnGetLocation.isEnabled = true
                            btnGetLocation.text = "📍 Get My GPS Location"
                        }
                    }
            }
        }.addOnFailureListener {
            tvGpsStatus.text = "❌ GPS error. Enter location manually."
            btnGetLocation.isEnabled = true
            btnGetLocation.text = "📍 Get My GPS Location"
        }
    }

    // ── CONVERT COORDS TO ADDRESS ─────────────────────
    private fun tryGetAddress(
        lat: Double,
        lng: Double,
        etLocation: EditText,
        tvGpsStatus: TextView,
        btnGetLocation: Button
    ) {
        try {
            val geocoder = Geocoder(this, Locale.getDefault())

            @Suppress("DEPRECATION")
            val addresses = geocoder.getFromLocation(lat, lng, 1)

            if (!addresses.isNullOrEmpty()) {
                val address = addresses[0]
                // Build a readable location name
                val locationName = buildString {
                    if (!address.subLocality.isNullOrEmpty())
                        append(address.subLocality)
                    else if (!address.locality.isNullOrEmpty())
                        append(address.locality)
                    if (!address.subAdminArea.isNullOrEmpty())
                        append(", ${address.subAdminArea}")
                    else if (!address.adminArea.isNullOrEmpty())
                        append(", ${address.adminArea}")
                }

                if (locationName.isNotBlank()) {
                    etLocation.setText(locationName)
                    tvGpsStatus.text =
                        "✅ Location found! (${String.format("%.4f", lat)}, " +
                                "${String.format("%.4f", lng)})"
                } else {
                    etLocation.setText(
                        "${String.format("%.4f", lat)}, ${String.format("%.4f", lng)}"
                    )
                    tvGpsStatus.text = "✅ GPS coordinates captured!"
                }
            } else {
                // No address found — use coordinates
                etLocation.setText(
                    "${String.format("%.4f", lat)}, ${String.format("%.4f", lng)}"
                )
                tvGpsStatus.text = "✅ GPS coordinates captured!"
            }
        } catch (e: Exception) {
            // Geocoder failed — use raw coordinates
            etLocation.setText(
                "${String.format("%.4f", lat)}, ${String.format("%.4f", lng)}"
            )
            tvGpsStatus.text = "✅ GPS captured! (edit name if needed)"
        }

        btnGetLocation.isEnabled = true
        btnGetLocation.text = "🔄 Refresh Location"
    }
}