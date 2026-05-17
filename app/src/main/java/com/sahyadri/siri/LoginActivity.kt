package com.sahyadri.siri

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider

class LoginActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var googleSignInClient: GoogleSignInClient
    private val RC_SIGN_IN = 9001
    private val WEB_CLIENT_ID =
        "608246684494-9172us1vmqpim6p371kl58emr9mk2mc5.apps.googleusercontent.com"

    private lateinit var progressBar: ProgressBar
    private lateinit var tvStatus: TextView
    private lateinit var btnGoogleSignIn: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        auth = FirebaseAuth.getInstance()

        // Already logged in → skip to main
        if (auth.currentUser != null) {
            goToMainApp()
            return
        }

        progressBar     = findViewById(R.id.progressBar)
        tvStatus        = findViewById(R.id.tvStatus)
        btnGoogleSignIn = findViewById(R.id.btnGoogleSignIn)
        val tvSkip      = findViewById<TextView>(R.id.tvSkipLogin)

        // Configure Google Sign-In
        val gso = GoogleSignInOptions
            .Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(WEB_CLIENT_ID)
            .requestEmail()
            .build()
        googleSignInClient = GoogleSignIn.getClient(this, gso)

        // Google Sign-In button
        btnGoogleSignIn.setOnClickListener {
            showLoading("Connecting to Google...")
            startActivityForResult(googleSignInClient.signInIntent, RC_SIGN_IN)
        }

        // Skip → anonymous sign in
        tvSkip.setOnClickListener {
            showLoading("Entering app...")
            signInAnonymously()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == RC_SIGN_IN) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            try {
                val account = task.getResult(ApiException::class.java)
                showLoading("Signing you in...")
                val credential = GoogleAuthProvider.getCredential(account.idToken!!, null)
                auth.signInWithCredential(credential)
                    .addOnSuccessListener { result ->
                        val name = result.user?.displayName ?: "User"
                        Toast.makeText(this, "✅ Welcome, $name!", Toast.LENGTH_SHORT).show()
                        goToMainApp()
                    }
                    .addOnFailureListener {
                        // Google auth failed → try anonymous
                        signInAnonymously()
                    }
            } catch (e: ApiException) {
                // Google sign-in failed → use anonymous
                tvStatus.text = "Google sign-in unavailable on emulator.\nUsing guest mode..."
                signInAnonymously()
            }
        }
    }

    private fun signInAnonymously() {
        showLoading("Entering as guest...")
        auth.signInAnonymously()
            .addOnSuccessListener {
                Toast.makeText(
                    this,
                    "✅ Welcome to Sahyadri-Siri!",
                    Toast.LENGTH_SHORT
                ).show()
                goToMainApp()
            }
            .addOnFailureListener { e ->
                hideLoading()
                tvStatus.text = "❌ Error: ${e.message}"
                Toast.makeText(
                    this,
                    "Please enable Anonymous Auth in Firebase Console!\n${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun goToMainApp() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun showLoading(message: String) {
        progressBar.visibility = View.VISIBLE
        tvStatus.text = message
        btnGoogleSignIn.isEnabled = false
    }

    private fun hideLoading() {
        progressBar.visibility = View.GONE
        btnGoogleSignIn.isEnabled = true
    }
}