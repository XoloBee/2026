package com.example.screenpet

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Settings.canDrawOverlays(this)) {
            summonPet()
        } else {
            Toast.makeText(this, "Grant 'Display over other apps' to summon pet", Toast.LENGTH_SHORT).show()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* pet works either way; notification is just hidden if denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val title = TextView(this).apply {
            text = "Ultra Screen Pet"
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, pad / 2)
        }

        val subtitle = TextView(this).apply {
            text = "3D-Styled Character • ${AnimationCatalog.all.size} Animations • Touch Zones: Ears, Face, Bell, Tail, Body"
            textSize = 13f
            setTextColor(Color.DKGRAY)
            setPadding(0, 0, 0, pad)
        }

        val summonBtn = MaterialButton(this).apply {
            text = "Summon / Reset Pet"
            setOnClickListener { ensureOverlayThenRun { summonPet() } }
        }

        val dismissBtn = Button(this).apply {
            text = "Dismiss Pet"
            setOnClickListener {
                stopService(Intent(this@MainActivity, PetOverlayService::class.java))
            }
        }

        val random1024Btn = MaterialButton(this).apply {
            text = "Play Random Animation (1–1024)"
            setOnClickListener {
                ensureOverlayThenRun {
                    val anim = AnimationCatalog.all[Random.nextInt(AnimationCatalog.all.size)]
                    val intent = Intent(this@MainActivity, PetOverlayService::class.java).apply {
                        action = PetOverlayService.ACTION_PLAY_INDEX
                        putExtra(PetOverlayService.EXTRA_ANIM_INDEX, anim.index)
                    }
                    startServiceCompat(intent)
                    Toast.makeText(this@MainActivity, "Playing ${anim.code}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(summonBtn)
        root.addView(dismissBtn)
        root.addView(random1024Btn)

        val catLabel = TextView(this).apply {
            text = "Trigger by Action / Zone:"
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, pad, 0, pad / 2)
        }
        root.addView(catLabel)

        PetCategory.entries.forEach { cat ->
            val btn = Button(this).apply {
                text = cat.name.replace('_', ' ')
                setOnClickListener {
                    ensureOverlayThenRun {
                        PetOverlayService.startWithCategory(this@MainActivity, cat)
                    }
                }
            }
            root.addView(btn)
        }

        setContentView(ScrollView(this).apply { addView(root) })

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun ensureOverlayThenRun(block: () -> Unit) {
        if (Settings.canDrawOverlays(this)) {
            block()
        } else {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            overlayPermissionLauncher.launch(intent)
        }
    }

    private fun summonPet() {
        val intent = Intent(this, PetOverlayService::class.java)
        startServiceCompat(intent)
    }

    private fun startServiceCompat(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }
}
