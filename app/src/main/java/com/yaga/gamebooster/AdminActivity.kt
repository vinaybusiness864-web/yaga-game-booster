package com.yaga.gamebooster

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * 👑 ADMIN PANEL — sirf owner (Vihan) ke liye.
 * PIN-protected, sab kuch local phone mein. Koi server nahi, koi tracking nahi.
 * PIN plain text mein save NAHI hota — salted SHA-256 hash save hota hai.
 */
class AdminActivity : Activity() {
    private val prefs get() = getSharedPreferences("yaga", MODE_PRIVATE)
    private val gold = Color.parseColor("#D4AF37")
    private val goldBright = Color.parseColor("#FFD700")
    private val bg = Color.parseColor("#0A0A0F")
    private val cardBg = Color.parseColor("#15151F")
    private val textMain = Color.parseColor("#F5EFE0")
    private val textDim = Color.parseColor("#9A958A")
    private var unlocked = false
    private lateinit var root: LinearLayout

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    // ---------- PIN (salted SHA-256) ----------
    private fun hashPin(pin: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest(("$salt:$pin:yaga-admin").toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
    private fun pinIsSet() = prefs.contains("admin_pin_hash")
    private fun setPin(pin: String) {
        val saltBytes = ByteArray(16); SecureRandom().nextBytes(saltBytes)
        val salt = saltBytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString("admin_pin_salt", salt)
            .putString("admin_pin_hash", hashPin(pin, salt)).apply()
    }
    private fun checkPin(pin: String): Boolean {
        val salt = prefs.getString("admin_pin_salt", "") ?: ""
        val stored = prefs.getString("admin_pin_hash", "") ?: ""
        return stored.isNotEmpty() && MessageDigest.isEqual(hashPin(pin, salt).toByteArray(), stored.toByteArray())
    }
    private fun validPin(pin: String) = pin.length in 4..8 && pin.all { it.isDigit() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = glassBackdrop()
            setPadding(dp(18), dp(22), dp(18), dp(28))
        }
        setContentView(ScrollView(this).apply { background = glassBackdrop(); addView(root) })
        showLock()
    }

    private fun header(sub: String) {
        root.removeAllViews()
        root.addView(android.widget.ImageView(this).apply {
            setImageResource(R.drawable.yaga_logo)
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            layoutParams = LinearLayout.LayoutParams(-1, dp(180)).apply { bottomMargin = dp(10) }
            contentDescription = "YAGA logo"
        })
        root.addView(TextView(this).apply {
            text = "👑 YAGA"; textSize = 15f; setTextColor(gold)
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); letterSpacing = 0.35f
        })
        root.addView(TextView(this).apply {
            text = "ADMIN PANEL"; textSize = 32f; setTextColor(textMain)
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = sub; textSize = 13f; setTextColor(textDim); setPadding(0, dp(2), 0, dp(16))
        })
    }

    private fun showLock() {
        unlocked = false
        header(if (pinIsSet()) "Boss, PIN daalo — panel khul jayega"
               else "Pehli baar setup: apna Admin PIN banao (4–8 digit)")
        val card = card("🔐 ADMIN PIN")
        val pinInput = pinField(if (pinIsSet()) "PIN daalo" else "Naya PIN (4–8 digit)")
        card.addView(pinInput)
        var confirmInput: EditText? = null
        if (!pinIsSet()) {
            confirmInput = pinField("PIN dobara daalo (confirm)")
            card.addView(confirmInput)
        }
        card.addView(goldButton(if (pinIsSet()) "🔓 Panel Kholo" else "✅ PIN Set Karo") {
            val pin = pinInput.text.toString().trim()
            if (pinIsSet()) {
                if (checkPin(pin)) { unlocked = true; showPanel(); toast("Welcome Boss 👑") }
                else toast("❌ Galat PIN")
            } else {
                val confirm = confirmInput?.text?.toString()?.trim() ?: ""
                when {
                    !validPin(pin) -> toast("PIN 4–8 digit ka rakho Boss")
                    pin != confirm -> toast("Dono PIN match nahi hue")
                    else -> { setPin(pin); unlocked = true; showPanel(); toast("✅ Admin PIN set ho gaya Boss") }
                }
            }
        })
        card.addView(note("PIN phone ke andar hashed (salted SHA-256) save hota hai, plain text mein kahin nahi. " +
            "PIN bhool gaye to app data clear karna padega (Settings → Apps → YAGA Game Booster → Storage → Clear data) — " +
            "us se settings bhi reset ho jayengi, isiliye PIN yaad rakho Boss."))
        root.addView(ghostButton("⬅ Wapas") { finish() })
    }

    private fun showPanel() {
        if (!unlocked) { showLock(); return }
        header("Full control tere haath mein Boss 👑 Sab local hai, koi server/tracking nahi.")

        // ---- Feature toggles ----
        val feat = card("🎛 FEATURE CONTROL")
        feat.addView(toggleRow("🔇 Gaali Bleep (default ON/OFF)", "bleep_on", true))
        feat.addView(toggleRow("🎧 Live Mode", "admin_live_enabled", true))
        feat.addView(toggleRow("🎛 Floating Soundboard", "admin_soundboard_enabled", true))
        feat.addView(toggleRow("⚡ FPS Overlay", "admin_fps_enabled", true))
        feat.addView(note("Toggle band karte hi wo feature main screen pe band ho jayega (app dobara khulne pe). Gaali Bleep ka toggle main screen wale switch se bhi juda hai."))

        // ---- Voice effects enable/disable ----
        val fxCard = card("🎙 VOICE EFFECTS ON/OFF")
        fxCard.addView(note("Jo effect band karoge wo main screen ki list se hat jayega."))
        val disabled = prefs.getStringSet("disabled_effects", emptySet())!!.toMutableSet()
        var row: LinearLayout? = null
        VoiceEffect.values().forEachIndexed { i, fx ->
            if (i % 2 == 0) { row = hRow(fxCard) }
            val sw = Switch(this).apply {
                text = fx.label; textSize = 13f; setTextColor(textMain)
                isChecked = fx.name !in disabled
                setOnCheckedChangeListener { _, on ->
                    val d = prefs.getStringSet("disabled_effects", emptySet())!!.toMutableSet()
                    if (on) d.remove(fx.name) else d.add(fx.name)
                    prefs.edit().putStringSet("disabled_effects", d).apply()
                }
            }
            row!!.addView(sw, weight())
        }

        // ---- Recognizer language default ----
        val langCard = card("🌐 RECOGNIZER LANGUAGE (DEFAULT)")
        val langs = listOf(
            "Auto/Hindi" to "hi-IN", "English" to "en-IN", "Marathi" to "mr-IN",
            "Punjabi" to "pa-IN", "Bengali" to "bn-IN", "Tamil" to "ta-IN",
            "Telugu" to "te-IN", "Urdu" to "ur-PK", "Spanish" to "es-ES"
        )
        val curLang = prefs.getString("bleep_locale", "hi-IN")
        langCard.addView(note("Abhi default: ${langs.firstOrNull { it.second == curLang }?.first ?: curLang} ($curLang). Main screen pe bhi language badal sakte ho, yahan wala default ban jayega."))
        var lrow: LinearLayout? = null
        langs.forEachIndexed { i, (label, code) ->
            if (i % 3 == 0) lrow = hRow(langCard)
            lrow!!.addView(ghostButton(label) {
                prefs.edit().putString("bleep_locale", code).apply()
                toast("🌐 Default language: $label"); showPanel()
            }, weight())
        }

        // ---- Custom words manager ----
        val wordCard = card("📝 CUSTOM BLEEP WORDS")
        val words = prefs.getStringSet("custom_bleep_words", emptySet())!!.toSortedSet()
        wordCard.addView(note(if (words.isEmpty()) "Koi custom word nahi hai. Neeche add karo — kisi bhi language/script mein."
                              else "${words.size} custom words hain. ✕ dabao to word hat jayega."))
        words.forEach { w ->
            val r = hRow(wordCard)
            r.addView(TextView(this).apply {
                text = "• $w"; setTextColor(textMain); textSize = 14f
            }, LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(ghostButton("✕ Hatao") {
                val s = prefs.getStringSet("custom_bleep_words", emptySet())!!.toMutableSet()
                s.remove(w); prefs.edit().putStringSet("custom_bleep_words", s).apply()
                toast("'$w' hat gaya"); showPanel()
            }, LinearLayout.LayoutParams(-2, -2))
        }
        val wordInput = textField("Naya word likho")
        wordCard.addView(wordInput)
        val wr = hRow(wordCard)
        wr.addView(goldButton("➕ Add Karo") {
            val w = wordInput.text.toString().trim()
            if (w.isEmpty() || w.length > 64) { toast("Word 1-64 character ka rakho Boss"); return@goldButton }
            val s = prefs.getStringSet("custom_bleep_words", emptySet())!!.toMutableSet()
            s.add(w); prefs.edit().putStringSet("custom_bleep_words", s).apply()
            toast("✅ '$w' add ho gaya"); showPanel()
        }, weight())
        wr.addView(ghostButton("📤 Words Export") { exportWords() }, weight())

        // ---- Theme + reactor defaults ----
        val themeCard = card("🎨 THEME + ARC REACTOR DEFAULT")
        val themeNames = listOf("👑 Golden Divine", "👻 Ghost Teal", "🔥 Crimson Alien")
        themeCard.addView(note("Abhi theme: ${themeNames[prefs.getInt("theme_idx", 0).coerceIn(0, 2)]}"))
        val trow = hRow(themeCard)
        themeNames.forEachIndexed { i, name ->
            trow.addView(ghostButton(name) {
                prefs.edit().putInt("theme_idx", i).apply()
                toast("$name default ho gaya — app dobara kholo"); showPanel()
            }, weight())
        }
        val crow = hRow(themeCard)
        listOf("Gold" to "#FFD700", "Cyan" to "#00E5FF", "Purple" to "#B388FF",
               "Red" to "#FF1744", "Green" to "#00E676").forEach { (label, hex) ->
            crow.addView(ghostButton("● $label") {
                prefs.edit().putString("reactor_color", hex).apply()
                toast("⚛ Reactor default rang: $label")
            }, weight())
        }

        // ---- Usage stats (local only) ----
        val statsCard = card("📊 USAGE STATS (SIRF IS PHONE PE)")
        statsCard.addView(TextView(this).apply {
            text = "🎙 Recordings: ${prefs.getInt("stat_recordings", 0)}\n" +
                   "🔇 Beeps lage: ${prefs.getInt("stat_beeps", 0)}\n" +
                   "⚡ Boosts: ${prefs.getInt("stat_boosts", 0)}"
            setTextColor(textMain); textSize = 15f; setLineSpacing(0f, 1.4f)
        })
        statsCard.addView(ghostButton("🗑 Stats Reset Karo") {
            prefs.edit().remove("stat_recordings").remove("stat_beeps").remove("stat_boosts").apply()
            toast("Stats reset ho gaye"); showPanel()
        })

        // ---- App info / storage ----
        val infoCard = card("ℹ APP INFO")
        val version = try {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (e: Exception) { "0.3.1" }
        val micOk = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val overlayOk = Settings.canDrawOverlays(this)
        infoCard.addView(TextView(this).apply {
            text = "Version: v$version\n" +
                   "Package: $packageName\n" +
                   "🎙 Mic permission: ${if (micOk) "✅ mili hui" else "❌ nahi mili"}\n" +
                   "🪟 Overlay permission: ${if (overlayOk) "✅ mili hui" else "❌ nahi mili"}\n" +
                   "💾 App storage: ${fmtSize(dirSize(filesDir) + dirSize(cacheDir))} " +
                   "(files ${fmtSize(dirSize(filesDir))} + cache ${fmtSize(dirSize(cacheDir))})"
            setTextColor(textMain); textSize = 14f; setLineSpacing(0f, 1.4f)
        })
        val irow = hRow(infoCard)
        irow.addView(ghostButton("🧹 Cache Saaf") {
            deleteRecursively(cacheDir); externalCacheDir?.let { deleteRecursively(it) }
            toast("Cache saaf ho gaya"); showPanel()
        }, weight())
        irow.addView(ghostButton("🗑 Recordings Saaf") {
            try { File(filesDir, "last_voice.pcm").delete() } catch (e: Exception) {}
            var n = 0
            try {
                val uri = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
                n = contentResolver.delete(uri,
                    "${android.provider.MediaStore.Downloads.RELATIVE_PATH} LIKE ?",
                    arrayOf("%Download/YAGA%"))
            } catch (e: Exception) {}
            toast(if (n > 0) "$n saved recordings hat gayi" else "App ki recording saaf ho gayi")
            showPanel()
        }, weight())

        // ---- Export / Import settings ----
        val ioCard = card("💾 SETTINGS EXPORT / IMPORT")
        ioCard.addView(note("Saari settings (toggles, theme, language, custom words, disabled effects) ek JSON file mein export karo. PIN export NAHI hota. Dusre phone pe import karke wahi setup mil jayega."))
        val iorow = hRow(ioCard)
        iorow.addView(goldButton("📤 Export JSON") { exportSettings() }, weight())
        iorow.addView(ghostButton("📥 Import JSON") {
            try {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
                }, 201)
            } catch (e: Exception) { toast("File picker nahi khula") }
        }, weight())

        // ---- Change PIN ----
        val pinCard = card("🔐 PIN BADLO")
        val curPin = pinField("Abhi wala PIN")
        val newPin = pinField("Naya PIN (4–8 digit)")
        pinCard.addView(curPin); pinCard.addView(newPin)
        pinCard.addView(goldButton("🔁 PIN Change Karo") {
            val cur = curPin.text.toString().trim()
            val nw = newPin.text.toString().trim()
            when {
                !checkPin(cur) -> toast("❌ Abhi wala PIN galat hai")
                !validPin(nw) -> toast("Naya PIN 4–8 digit ka rakho")
                else -> { setPin(nw); toast("✅ PIN badal gaya Boss"); showPanel() }
            }
        })

        root.addView(ghostButton("🔒 Lock Karo + Wapas") { finish() })
        root.addView(TextView(this).apply {
            text = "YAGA Game Booster v0.3.1 • Admin Panel • Made for Boss 👑"
            setTextColor(textDim); textSize = 11f; gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0)
        })
    }

    // ---------- Export / Import ----------
    private fun settingsJson(): JSONObject {
        val o = JSONObject()
        o.put("app", "yaga-game-booster"); o.put("version", "0.3.1")
        o.put("bleep_on", prefs.getBoolean("bleep_on", true))
        o.put("admin_live_enabled", prefs.getBoolean("admin_live_enabled", true))
        o.put("admin_soundboard_enabled", prefs.getBoolean("admin_soundboard_enabled", true))
        o.put("admin_fps_enabled", prefs.getBoolean("admin_fps_enabled", true))
        o.put("theme_idx", prefs.getInt("theme_idx", 0))
        o.put("reactor_color", prefs.getString("reactor_color", "#FFD700"))
        o.put("bleep_locale", prefs.getString("bleep_locale", "hi-IN"))
        o.put("custom_bleep_words", JSONArray(prefs.getStringSet("custom_bleep_words", emptySet())!!.toList()))
        o.put("disabled_effects", JSONArray(prefs.getStringSet("disabled_effects", emptySet())!!.toList()))
        return o
    }

    private fun exportSettings() {
        val json = settingsJson().toString(2)
        // Downloads/YAGA mein JSON file save karo (bina kisi extra permission ke)
        var saved = false
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Downloads.DISPLAY_NAME, "yaga-booster-settings.json")
                    put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/json")
                    put(android.provider.MediaStore.Downloads.RELATIVE_PATH,
                        android.os.Environment.DIRECTORY_DOWNLOADS + "/YAGA")
                }
                val uri = contentResolver.insert(
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                    saved = true
                }
            }
        } catch (e: Exception) {}
        toast(if (saved) "💾 Saved: Downloads/YAGA/yaga-booster-settings.json" else "Share se bhej raha hoon")
        try {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "YAGA Game Booster settings")
                putExtra(Intent.EXTRA_TEXT, json)
            }, "YAGA settings export karo"))
        } catch (e: Exception) { if (!saved) toast("Export fail: ${e.message}") }
    }

    private fun exportWords() {
        val words = prefs.getStringSet("custom_bleep_words", emptySet())!!.sorted()
        if (words.isEmpty()) { toast("Export karne ko koi custom word nahi hai"); return }
        try {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, words.joinToString("\n"))
            }, "Custom bleep words export karo"))
        } catch (e: Exception) { toast("Export fail: ${e.message}") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 201 || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        try {
            val bytes = contentResolver.openInputStream(uri)?.readBytes()
                ?: throw Exception("File padhi nahi gayi")
            if (bytes.size > 262144) throw Exception("File bahut badi hai (max 256KB)")
            val text = String(bytes, Charsets.UTF_8)
            val o = JSONObject(text)
            if (o.optString("app") != "yaga-game-booster") { toast("Ye YAGA settings file nahi hai Boss"); return }
            val e = prefs.edit()
            e.putBoolean("bleep_on", o.optBoolean("bleep_on", true))
            e.putBoolean("admin_live_enabled", o.optBoolean("admin_live_enabled", true))
            e.putBoolean("admin_soundboard_enabled", o.optBoolean("admin_soundboard_enabled", true))
            e.putBoolean("admin_fps_enabled", o.optBoolean("admin_fps_enabled", true))
            e.putInt("theme_idx", o.optInt("theme_idx", 0).coerceIn(0, 2))
            e.putString("reactor_color", o.optString("reactor_color", "#FFD700")
                .takeIf { Regex("^#[0-9A-Fa-f]{6}$").matches(it) } ?: "#FFD700")
            e.putString("bleep_locale", o.optString("bleep_locale", "hi-IN")
                .takeIf { Regex("^[a-z]{2,3}-[A-Z]{2}$").matches(it) } ?: "hi-IN")
            fun arr(key: String): Set<String> {
                val a = o.optJSONArray(key) ?: return emptySet()
                return (0 until minOf(a.length(), 500)).map { a.optString(it).trim() }.filter { it.isNotEmpty() && it.length <= 64 }.toSet()
            }
            e.putStringSet("custom_bleep_words", arr("custom_bleep_words"))
            e.putStringSet("disabled_effects", arr("disabled_effects").filter { w -> VoiceEffect.values().any { it.name == w } }.toSet())
            e.apply()
            toast("✅ Settings import ho gayi Boss — app dobara kholo")
            showPanel()
        } catch (ex: Exception) { toast("Import fail: ${ex.message}") }
    }

    // ---------- helpers ----------
    private fun dirSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
    private fun deleteRecursively(dir: File?) {
        dir?.listFiles()?.forEach { if (it.isDirectory) deleteRecursively(it); it.delete() }
    }
    private fun fmtSize(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
        bytes >= 1024 -> "%.1f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }


    // iPhone-style liquid glass GUI
    private fun glassBackdrop() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.parseColor("#2A0A3D"), bg, Color.parseColor("#0B1030"), Color.parseColor("#1A0530")))
    private fun glassPanel() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.parseColor("#3DFFFFFF"), Color.parseColor("#1AFFFFFF"), Color.parseColor("#26B388FF"))
    ).apply { cornerRadius = dp(28).toFloat(); setStroke(dp(1), Color.parseColor("#59FFFFFF")) }
    private fun glassChip() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.parseColor("#33FFFFFF"), Color.parseColor("#14FFFFFF"))
    ).apply { cornerRadius = dp(22).toFloat(); setStroke(dp(1), Color.parseColor("#4DFFFFFF")) }

    private fun card(title: String): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = glassPanel()
            elevation = dp(6).toFloat()
            setPadding(dp(16), dp(14), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) }
        }
        c.addView(TextView(this).apply {
            text = title; setTextColor(goldBright); textSize = 16f
            typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, dp(8))
        })
        root.addView(c); return c
    }
    private fun note(s: String) = TextView(this).apply {
        text = s; setTextColor(textDim); textSize = 12.5f; setLineSpacing(0f, 1.3f)
        setPadding(0, dp(6), 0, dp(4))
    }
    private fun hRow(parent: LinearLayout): LinearLayout {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        }
        parent.addView(r); return r
    }
    private fun weight() = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6); marginStart = dp(2) }
    private fun goldButton(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label; setTextColor(Color.BLACK); textSize = 15f; typeface = Typeface.DEFAULT_BOLD
        isAllCaps = false
        background = GradientDrawable().apply {
            colors = intArrayOf(Color.parseColor("#F5D76E"), Color.parseColor("#B8860B"))
            orientation = GradientDrawable.Orientation.LEFT_RIGHT
            cornerRadius = dp(14).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        setOnClickListener { onClick() }
    }
    private fun ghostButton(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label; setTextColor(goldBright); textSize = 13.5f; isAllCaps = false
        background = glassChip()
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        setOnClickListener { onClick() }
    }
    private fun toggleRow(label: String, key: String, def: Boolean) = Switch(this).apply {
        text = label; textSize = 15f; setTextColor(textMain)
        isChecked = prefs.getBoolean(key, def)
        setPadding(0, dp(6), 0, dp(6))
        setOnCheckedChangeListener { _, on ->
            prefs.edit().putBoolean(key, on).apply()
            toast("$label: ${if (on) "ON ✅" else "OFF ❌"}")
        }
    }
    private fun pinField(hintText: String) = EditText(this).apply {
        hint = hintText; setHintTextColor(textDim); setTextColor(textMain); textSize = 18f
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = glassChip()
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
    }
    private fun textField(hintText: String) = EditText(this).apply {
        hint = hintText; setHintTextColor(textDim); setTextColor(textMain); textSize = 14f
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = glassChip()
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
    }
}
