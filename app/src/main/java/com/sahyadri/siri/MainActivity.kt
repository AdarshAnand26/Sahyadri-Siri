package com.sahyadri.siri

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var mMap: GoogleMap
    private val db = FirebaseFirestore.getInstance()

    private lateinit var btnNavMap: Button
    private lateinit var btnNavReport: Button
    private lateinit var btnNavAlerts: Button
    private lateinit var btnNavLearn: Button
    private lateinit var alertBanner: LinearLayout
    private lateinit var tvAlertText: TextView
    private lateinit var tvReportCount: TextView
    private lateinit var contentFrame: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        btnNavMap     = findViewById(R.id.btnNavMap)
        btnNavReport  = findViewById(R.id.btnNavReport)
        btnNavAlerts  = findViewById(R.id.btnNavAlerts)
        btnNavLearn   = findViewById(R.id.btnNavLearn)
        alertBanner   = findViewById(R.id.alertBanner)
        tvAlertText   = findViewById(R.id.tvAlertText)
        tvReportCount = findViewById(R.id.tvReportCount)
        contentFrame  = findViewById(R.id.contentFrame)

// Show user name in header if logged in
        val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (user != null) {
            tvReportCount.text =
                "Hi, ${user.displayName?.split(" ")?.first() ?: "User"}!"
        }
        // Show map tab first
        showMapTab()

        btnNavMap.setOnClickListener    { showMapTab() }
        btnNavReport.setOnClickListener {
            startActivity(Intent(this, ReportActivity::class.java))
        }
        btnNavAlerts.setOnClickListener { showAlertsTab() }
        btnNavLearn.setOnClickListener  { showLearnTab() }
        // Long press header to logout
        findViewById<TextView>(R.id.tvReportCount).setOnLongClickListener {
            com.google.firebase.auth.FirebaseAuth.getInstance().signOut()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            true
        }
    }

    // ── SHOW MAP TAB ──────────────────────────────────
    private fun showMapTab() {
        setActiveButton(btnNavMap)
        contentFrame.removeAllViews()
        val view = LayoutInflater.from(this)
            .inflate(R.layout.fragment_map, contentFrame, false)
        contentFrame.addView(view)

        val mapFragment = supportFragmentManager
            .findFragmentById(R.id.map) as? SupportMapFragment
            ?: SupportMapFragment.newInstance().also {
                supportFragmentManager.beginTransaction()
                    .replace(R.id.map, it).commit()
            }
        mapFragment.getMapAsync(this)
    }

    // ── SHOW ALERTS TAB ───────────────────────────────
    private fun showAlertsTab() {
        setActiveButton(btnNavAlerts)
        contentFrame.removeAllViews()
        val view = LayoutInflater.from(this)
            .inflate(R.layout.fragment_alerts, contentFrame, false)
        contentFrame.addView(view)
        val container = view.findViewById<LinearLayout>(R.id.alertsContainer)
        loadAlerts(container)
    }

    // ── SHOW LEARN TAB ────────────────────────────────
    private fun showLearnTab() {
        setActiveButton(btnNavLearn)
        contentFrame.removeAllViews()
        val view = LayoutInflater.from(this)
            .inflate(R.layout.fragment_learn, contentFrame, false)
        contentFrame.addView(view)
    }

    // ── MAP READY ─────────────────────────────────────
    override fun onMapReady(googleMap: GoogleMap) {
        mMap = googleMap
        mMap.moveCamera(
            CameraUpdateFactory.newLatLngZoom(LatLng(17.9307, 73.6477), 8f)
        )
        loadMarkersFromFirebase()
    }

    // ── LOAD MARKERS FROM FIREBASE ────────────────────
    private fun loadMarkersFromFirebase() {
        if (!::mMap.isInitialized) return
        mMap.clear()
        var pollutedCount = 0

        db.collection("waterReports")
            .get()
            .addOnSuccessListener { documents ->
                var count = 0
                for (doc in documents) {
                    val location  = doc.getString("location")  ?: "Unknown"
                    val status    = doc.getString("status")    ?: "Moderate"
                    val clarity   = doc.getLong("clarity")     ?: 3
                    val flow      = doc.getString("flow")      ?: "-"
                    val smell     = doc.getString("smell")     ?: "-"
                    val latitude  = doc.getDouble("latitude")  ?: 17.9307
                    val longitude = doc.getDouble("longitude") ?: 73.6477

                    // PRD colors: Blue=Clean, Yellow=Moderate, Orange=Polluted
                    val color = when (status) {
                        "Clean"    -> BitmapDescriptorFactory.HUE_AZURE
                        "Polluted" -> BitmapDescriptorFactory.HUE_ORANGE
                        else       -> BitmapDescriptorFactory.HUE_YELLOW
                    }

                    val emoji = when (status) {
                        "Clean"    -> "🔵"
                        "Polluted" -> "🟤"
                        else       -> "🟡"
                    }

                    if (status == "Polluted") pollutedCount++

                    mMap.addMarker(
                        MarkerOptions()
                            .position(LatLng(latitude, longitude))
                            .title("$emoji $location")
                            .snippet(
                                "Status: $status | Clarity: $clarity/5 | " +
                                        "Flow: $flow | Smell: $smell"
                            )
                            .icon(BitmapDescriptorFactory.defaultMarker(color))
                    )
                    count++
                }

                tvReportCount.text = "$count reports"

                if (pollutedCount > 0) {
                    alertBanner.visibility = View.VISIBLE
                    tvAlertText.text =
                        "⚠️ $pollutedCount polluted source(s) nearby! Avoid use."
                } else {
                    alertBanner.visibility = View.GONE
                }
            }
            .addOnFailureListener {
                tvReportCount.text = "error loading"
            }
    }

    // ── LOAD ALERTS LIST ──────────────────────────────
    private fun loadAlerts(container: LinearLayout) {
        container.removeAllViews()

        db.collection("waterReports")
            .get()
            .addOnSuccessListener { documents ->
                var hasAlerts = false

                for (doc in documents) {
                    val location = doc.getString("location") ?: "Unknown"
                    val status   = doc.getString("status")   ?: "Moderate"
                    val clarity  = doc.getLong("clarity")    ?: 3
                    val smell    = doc.getString("smell")    ?: "-"

                    if (status == "Clean") continue
                    hasAlerts = true

                    val bgColor = if (status == "Polluted")
                        Color.parseColor("#5C0000")
                    else
                        Color.parseColor("#4a3800")

                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setBackgroundColor(bgColor)
                        setPadding(32, 24, 32, 24)
                        val lp = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { setMargins(0, 0, 0, 24) }
                        layoutParams = lp
                    }

                    val emoji = if (status == "Polluted") "🔴" else "🟡"

                    card.addView(TextView(this).apply {
                        text = "$emoji $location — $status"
                        textSize = 15f
                        setTextColor(Color.WHITE)
                        setTypeface(null, Typeface.BOLD)
                    })

                    card.addView(TextView(this).apply {
                        text = "Clarity: $clarity/5 | Smell: $smell\n" +
                                if (status == "Polluted")
                                    "⚠️ Do NOT use this water source!"
                                else
                                    "⚠️ Use with caution. Boil before drinking."
                        textSize = 13f
                        setTextColor(Color.parseColor("#FFCCCC"))
                        setPadding(0, 8, 0, 0)
                    })

                    container.addView(card)
                }

                if (!hasAlerts) {
                    container.addView(TextView(this).apply {
                        text = "✅ No alerts right now!\nAll reported sources look okay."
                        textSize = 15f
                        setTextColor(Color.parseColor("#7ecfff"))
                        gravity = Gravity.CENTER
                        setPadding(0, 60, 0, 0)
                    })
                }
            }
    }

    // ── HIGHLIGHT ACTIVE TAB ──────────────────────────
    private fun setActiveButton(active: Button) {
        listOf(btnNavMap, btnNavReport, btnNavAlerts, btnNavLearn).forEach { btn ->
            btn.backgroundTintList = ColorStateList.valueOf(
                Color.parseColor(if (btn == active) "#1a8cff" else "#063050")
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (::mMap.isInitialized) loadMarkersFromFirebase()
    }
}