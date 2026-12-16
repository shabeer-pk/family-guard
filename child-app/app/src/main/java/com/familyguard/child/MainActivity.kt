package com.familyguard.child

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * One-time setup screen (done by the parent on the child's phone):
 * 1. sign in with the parent's Family Guard account
 * 2. give the phone a name ("Ammu's phone")
 * 3. allow Usage Access
 */
class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView
    private lateinit var email: EditText
    private lateinit var password: EditText
    private lateinit var name: EditText
    private lateinit var signIn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        fun label(t: String) = TextView(this).apply { text = t; textSize = 16f }.also(col::addView)

        label("Family Guard: Child setup").textSize = 22f
        status = label("").apply { setPadding(0, pad, 0, pad) }

        email = EditText(this).apply {
            hint = "Parent email"; inputType = InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }.also(col::addView)
        password = EditText(this).apply {
            hint = "Password"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }.also(col::addView)
        name = EditText(this).apply {
            hint = "ഈ ഫോണിന്റെ പേര് (ഉദാ: Ammu's phone)"
            setText(Prefs(this@MainActivity).deviceName)
        }.also(col::addView)

        signIn = Button(this).apply { text = "1. Sign in & save" }.also(col::addView)
        signIn.setOnClickListener { doSignIn() }

        Button(this).apply { text = "2. Usage Access അനുവദിക്കുക" }.also(col::addView)
            .setOnClickListener { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }

        label(
            "\n3. App block ചെയ്യാൻ Device Owner ആക്കണം (ഒരു തവണ, computer-ൽ നിന്ന്):\n" +
            "adb shell dpm set-device-owner com.familyguard.child/.AdminReceiver"
        ).apply { textSize = 13f; gravity = Gravity.START }

        setContentView(ScrollView(this).apply { addView(col) })

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val signedIn = FirebaseAuth.getInstance().currentUser
        val access = UsageCollector.hasUsageAccess(this)
        val owner = PolicyEnforcer(this).isDeviceOwner()
        fun mark(ok: Boolean) = if (ok) "✅" else "❌"
        status.text = buildString {
            appendLine("${mark(signedIn != null)} Signed in ${signedIn?.email ?: ""}")
            appendLine("${mark(access)} Usage Access (app usage കാണാൻ)")
            appendLine("${mark(owner)} Device Owner (app block / time limit നടപ്പാക്കാൻ)")
        }
        if (signedIn != null) {
            email.isEnabled = false; password.isEnabled = false
            signIn.text = "1. Save phone name"
            MonitorService.start(this)
        }
    }

    private fun doSignIn() {
        val prefs = Prefs(this)
        prefs.deviceName = name.text.toString().trim()
        val auth = FirebaseAuth.getInstance()
        if (auth.currentUser != null) { refresh(); return }
        lifecycleScope.launch {
            try {
                auth.signInWithEmailAndPassword(
                    email.text.toString().trim(), password.text.toString()
                ).await()
                password.setText("")
                refresh()
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Sign in failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
