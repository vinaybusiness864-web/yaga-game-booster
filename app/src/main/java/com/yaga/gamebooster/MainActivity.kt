package com.yaga.gamebooster

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.ContentValues
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.MediaStore
import android.provider.Settings
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.MotionEvent
import android.widget.EditText
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import kotlin.concurrent.thread

class MainActivity : Activity() {
    // Themes (reference photos se inspired mood, photos copy nahi)
    data class YagaTheme(val name: String, val accent: String, val bright: String,
                         val bg: String, val card: String, val gradA: String, val gradB: String)
    private val themes = listOf(
        YagaTheme("👑 Golden Divine", "#D4AF37", "#FFD700", "#0A0A0F", "#15151F", "#F5D76E", "#B8860B"),
        YagaTheme("👻 Ghost Teal", "#1FA8A0", "#3FFFE8", "#04100F", "#0A1B1A", "#5FF5E2", "#0E6E68"),
        YagaTheme("🔥 Crimson Alien", "#C62828", "#FF5722", "#120505", "#1F0D0D", "#FF8A50", "#8E1414")
    )
    private var theme = themes[0]
    private var gold = Color.parseColor("#D4AF37")
    private var goldBright = Color.parseColor("#FFD700")
    private var bg = Color.parseColor("#0A0A0F")
    private var cardBg = Color.parseColor("#15151F")

    private fun applyThemeColors() {
        val idx = getSharedPreferences("yaga", MODE_PRIVATE).getInt("theme_idx", 0)
        theme = themes[idx.coerceIn(0, themes.size - 1)]
        gold = Color.parseColor(theme.accent)
        goldBright = Color.parseColor(theme.bright)
        bg = Color.parseColor(theme.bg)
        cardBg = Color.parseColor(theme.card)
    }

    private fun selectTheme(idx: Int) {
        getSharedPreferences("yaga", MODE_PRIVATE).edit().putInt("theme_idx", idx).apply()
        toast("${themes[idx].name} theme lag gaya 👑")
        recreate()
    }
    private val textMain = Color.parseColor("#F5EFE0")
    private val textDim = Color.parseColor("#9A958A")

    private lateinit var statsText: TextView
    private lateinit var statusText: TextView
    private lateinit var recordBtn: Button
    private lateinit var liveBtn: Button
    private val effectButtons = mutableListOf<Pair<VoiceEffect, Button>>()
    private var selectedEffect = VoiceEffect.BABY

    @Volatile private var recording = false
    @Volatile private var live = false

    // ---- Gaali Bleep state ----
    private var bleepEnabled = true
    private var bleepLocale = "hi-IN"
    private val langButtons = mutableListOf<Button>()
    private val langOptions = listOf(
        "Auto (Hindi+Eng)" to "hi-IN", "Hindi" to "hi-IN", "English" to "en-IN",
        "Marathi" to "mr-IN", "Punjabi" to "pa-IN", "Bengali" to "bn-IN",
        "Tamil" to "ta-IN", "Telugu" to "te-IN", "Kannada" to "kn-IN",
        "Malayalam" to "ml-IN", "Gujarati" to "gu-IN", "Urdu" to "ur-PK",
        "Spanish" to "es-ES", "French" to "fr-FR", "German" to "de-DE",
        "Russian" to "ru-RU", "Arabic" to "ar-SA", "Japanese" to "ja-JP",
        "Korean" to "ko-KR", "Chinese" to "zh-CN", "Portuguese" to "pt-BR"
    )
    private lateinit var customWordsText: TextView
    private lateinit var transcriptInput: EditText
    private var recognizer: SpeechRecognizer? = null
    @Volatile private var recogStartMs = 0L
    private val wordEvents = ConcurrentLinkedQueue<Pair<String, Long>>() // word -> ms since start
    @Volatile private var lastTranscript = ""
    private var bleepedPcm: ShortArray? = null
    @Volatile private var manualBleep = false
    private val liveBleepWindows = ConcurrentLinkedQueue<LongRange>() // stream-ms windows

    private fun customWords(): MutableSet<String> =
        getSharedPreferences("yaga", MODE_PRIVATE)
            .getStringSet("custom_bleep_words", emptySet())!!.toMutableSet()

    private fun saveCustomWords(words: Set<String>) {
        getSharedPreferences("yaga", MODE_PRIVATE).edit()
            .putStringSet("custom_bleep_words", words).apply()
        refreshCustomWordsText()
    }

    private fun refreshCustomWordsText() {
        if (!::customWordsText.isInitialized) return
        val w = customWords()
        customWordsText.text = if (w.isEmpty())
            "Tumhare custom words: (koi nahi — neeche add karo, kisi bhi language/script mein)"
        else "Tumhare custom words (${w.size}): " + w.joinToString(", ")
    }
    private var recordedPcm: ShortArray? = null
    private var savedUri: Uri? = null
    private var ownFps = 0
    private var frameCount = 0
    private var lastFrameTime = 0L
    private val handler = Handler(Looper.getMainLooper())

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyThemeColors()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = glassBackdrop()
            setPadding(dp(18), dp(22), dp(18), dp(28))
        }
        root.addView(android.widget.ImageView(this).apply {
            setImageResource(R.drawable.yaga_logo)
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            layoutParams = LinearLayout.LayoutParams(-1, dp(220)).apply { bottomMargin = dp(10) }
            contentDescription = "YAGA logo"
        })
        root.addView(TextView(this).apply {
            text = "👑 YAGA"; textSize = 15f; setTextColor(gold)
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); letterSpacing = 0.35f
        })
        root.addView(TextView(this).apply {
            text = "GAME BOOSTER"; textSize = 34f; setTextColor(textMain)
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = "Voice Changer  •  Gaali Bleep  •  FPS  •  Performance"
            textSize = 13f; setTextColor(textDim); setPadding(0, dp(2), 0, dp(16))
        })

        // ---- Arc Reactor + Themes ----
        val reactor = ArcReactorView(this).apply {
            coreColor = try {
                Color.parseColor(getSharedPreferences("yaga", MODE_PRIVATE)
                    .getString("reactor_color", null) ?: theme.bright)
            } catch (e: Exception) { goldBright }
            layoutParams = LinearLayout.LayoutParams(-1, dp(190))
        }
        root.addView(reactor)
        root.addView(TextView(this).apply {
            text = "⚛ YAGA CORE — tap karo, pulse marega"
            setTextColor(textDim); textSize = 11.5f; gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(12))
        })
        val themeCard = card(root, "🎨 THEMES")
        themeCard.addView(note("Teen mood themes — Golden Divine (sunehra royal), Ghost Teal (dark horror teal glow), Crimson Alien (laal aag wala). Theme badalte hi poori app + Arc Reactor ka rang badal jayega, choice save rahegi."))
        val themeRow = hRow(themeCard)
        themes.forEachIndexed { i, t ->
            themeRow.addView(ghostButton(t.name) { selectTheme(i) }, weight())
        }
        val colorRow = hRow(themeCard)
        listOf("Gold" to "#FFD700", "Cyan" to "#00E5FF", "Purple" to "#B388FF",
               "Red" to "#FF1744", "Green" to "#00E676").forEach { (label, hex) ->
            colorRow.addView(ghostButton("● $label") {
                reactor.coreColor = Color.parseColor(hex)
                getSharedPreferences("yaga", MODE_PRIVATE).edit()
                    .putString("reactor_color", hex).apply()
                status("⚛ Arc Reactor rang: $label")
            }, weight())
        }

        // ---- Stats ----
        val statsCard = card(root, "📊 LIVE STATS")
        statsText = TextView(this).apply { setTextColor(textMain); textSize = 15f; setLineSpacing(0f, 1.35f) }
        statsCard.addView(statsText)
        statsCard.addView(goldButton("📶 Network Latency Test") { testLatency() })

        // ---- Boost ----
        val boostCard = card(root, "🚀 BOOST KARO")
        boostCard.addView(note("Ek tap mein: app cache saaf, apne background process band, memory free. Note: Android kisi app ko dusri apps zabardasti band karne nahi deta — isiliye neeche Device Care ka button bhi hai, wahan se sab background apps ek saath band honge."))
        boostCard.addView(goldButton("⚡ BOOST NOW") { doBoost() })
        val row1 = hRow(boostCard)
        row1.addView(ghostButton("🎮 Roblox Khelo") { launchRoblox() }, weight())
        row1.addView(ghostButton("🧹 Device Care") { openDeviceCare() }, weight())
        val row2 = hRow(boostCard)
        row2.addView(ghostButton("🔕 DND Settings") { openSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, Settings.ACTION_SOUND_SETTINGS) }, weight())
        row2.addView(ghostButton("🔋 Battery") { openSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS, Settings.ACTION_SETTINGS) }, weight())
        boostCard.addView(TextView(this).apply {
            text = "Game se pehle checklist:"; setTextColor(goldBright); textSize = 14f
            setPadding(0, dp(12), 0, dp(4))
        })
        listOf(
            "Recent apps sab band kar diye",
            "DND on hai (call/notification disturb nahi karega)",
            "Brightness theek hai, phone garam nahi hai",
            "WiFi strong hai / data stable hai",
            "Charging pe khel raha hai to cover hata diya (heat kam)"
        ).forEach { label ->
            boostCard.addView(CheckBox(this).apply {
                text = label; setTextColor(textMain); textSize = 13.5f
                buttonTintList = android.content.res.ColorStateList.valueOf(gold)
            })
        }

        // ---- Game Profiles ----
        val profileCard = card(root, "🎮 GAME PROFILES")
        profileCard.addView(note("Game chuno — profile ke hisaab se tip milegi aur game ek tap mein khulega. Sach: profile FPS zabardasti nahi badhata, ye sahi settings + checklist ka shortcut hai."))
        val games = listOf(
            Triple("🟥 Roblox", "com.roblox.client", "Voice Changer + Soundboard + Gaali Bleep best rahega. Graphics quality manual rakho."),
            Triple("🪖 BGMI", "com.pubg.imobile", "Smooth + Extreme FPS setting, DND on, brightness full."),
            Triple("🔥 Free Fire", "com.dts.freefireth", "High FPS mode on, recent apps band, DND on."),
            Triple("⛏ Minecraft", "com.mojang.minecraftpe", "Render distance kam rakho, fancy graphics off = smooth."),
            Triple("🎯 COD Mobile", "com.activision.callofduty.shooter", "Frame rate Max, graphics Medium, DND on."),
            Triple("⚔ Genshin", "com.miHoYo.GenshinImpact", "Graphics Low/Medium, phone garam ho to break lo.")
        )
        var gameRow: LinearLayout? = null
        games.forEachIndexed { i, (label, pkg, tip) ->
            if (i % 3 == 0) gameRow = hRow(profileCard)
            gameRow!!.addView(ghostButton(label) {
                status("🎮 $label profile: $tip")
                val intent = packageManager.getLaunchIntentForPackage(pkg)
                if (intent != null) {
                    toast("$label khul raha hai… pehle Boost kar lena tha Boss 😄")
                    startActivity(intent)
                } else toast("$label installed nahi mila")
            }, weight())
        }


        // ---- My Games (user-added) ----
        val myCard = card(root, "🕹 MERE GAMES (Add Game)")
        myCard.addView(note("Koi bhi installed game/app yahan add karo — list app ke andar save rahegi. Game tap karte hi booster options (FPS overlay / Soundboard / Gaali Bleep) us game ki setting se lag ke game khulega. ✕ se game hata sakte ho."))
        val myList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        myCard.addView(myList)
        fun myGames(): MutableSet<String> = getSharedPreferences("yaga", MODE_PRIVATE)
            .getStringSet("my_games", emptySet())!!.toMutableSet()
        fun saveMyGames(set: Set<String>) = getSharedPreferences("yaga", MODE_PRIVATE)
            .edit().putStringSet("my_games", set).apply()
        lateinit var refreshMyGames: () -> Unit
        refreshMyGames = {
            myList.removeAllViews()
            val set = myGames().sortedBy { it.substringAfter("|").lowercase() }
            if (set.isEmpty()) myList.addView(note("Abhi koi game add nahi hai Boss — neeche se pehla game add karo 👇"))
            set.forEach { entry ->
                val pkg = entry.substringBefore("|"); val label = entry.substringAfter("|", pkg)
                val pr = getSharedPreferences("yaga", MODE_PRIVATE)
                val r = hRow(myList)
                r.addView(goldButton("▶ $label") {
                    if (pr.getBoolean("game_fps_$pkg", true)) startOverlay()
                    if (pr.getBoolean("game_sb_$pkg", false)) startSoundboard()
                    bleepEnabled = pr.getBoolean("game_bleep_$pkg", true)
                    pr.edit().putBoolean("bleep_on", bleepEnabled).apply()
                    val intent = packageManager.getLaunchIntentForPackage(pkg)
                    if (intent != null) { toast("$label khul raha hai Boss 🎮"); startActivity(intent) }
                    else toast("$label installed nahi mila (uninstall ho gaya?)")
                }, weight())
                r.addView(ghostButton("✕") {
                    val cur = myGames(); cur.remove(entry); saveMyGames(cur)
                    toast("$label hata diya"); refreshMyGames()
                }, weight())
                val tr = hRow(myList)
                listOf("⚡FPS" to "game_fps_$pkg", "🎛Sound" to "game_sb_$pkg", "🔇Bleep" to "game_bleep_$pkg")
                    .forEach { (lbl, key) ->
                        val def = key != "game_sb_$pkg"
                        lateinit var tb: Button
                        fun paint() { tb.text = "$lbl ${if (pr.getBoolean(key, def)) "ON" else "OFF"}" }
                        tb = ghostButton("") {
                            pr.edit().putBoolean(key, !pr.getBoolean(key, def)).apply(); paint()
                        }
                        paint(); tr.addView(tb, weight())
                    }
            }
        }
        refreshMyGames()
        myCard.addView(goldButton("➕ Installed Apps Se Game Add Karo") {
            try {
                val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val apps = packageManager.queryIntentActivities(main, 0)
                    .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
                    .filter { it.first != packageName }.distinctBy { it.first }
                    .sortedBy { it.second.lowercase() }
                if (apps.isEmpty()) { toast("Koi app nahi mila Boss"); return@goldButton }
                // Searchable full launchable-app picker
                val shown = apps.toMutableList()
                val adapter = android.widget.ArrayAdapter(this,
                    android.R.layout.simple_list_item_1, shown.map { it.second }.toMutableList())
                val listView = android.widget.ListView(this).apply { this.adapter = adapter }
                val search = EditText(this).apply {
                    hint = "🔍 Game/app search karo… (${apps.size} apps mile)"
                    setHintTextColor(textDim); setTextColor(textMain); textSize = 15f
                    setPadding(dp(14), dp(12), dp(14), dp(12)); background = glassChip()
                }
                val box = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(8))
                    addView(search)
                    addView(listView, LinearLayout.LayoutParams(-1, dp(420)))
                }
                val dlg = android.app.AlertDialog.Builder(this)
                    .setTitle("Game chuno Boss 🎮").setView(box)
                    .setNegativeButton("Band Karo", null).create()
                search.addTextChangedListener(object : android.text.TextWatcher {
                    override fun afterTextChanged(e: android.text.Editable?) {
                        val q = e?.toString()?.trim()?.lowercase() ?: ""
                        shown.clear()
                        shown.addAll(if (q.isEmpty()) apps else apps.filter {
                            it.second.lowercase().contains(q) || it.first.lowercase().contains(q) })
                        adapter.clear(); adapter.addAll(shown.map { it.second }); adapter.notifyDataSetChanged()
                    }
                    override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                    override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                })
                listView.setOnItemClickListener { _, _, which, _ ->
                    if (which in shown.indices) {
                        val (pkg, label) = shown[which]
                        val cur = myGames(); cur.add("$pkg|$label"); saveMyGames(cur)
                        refreshMyGames(); status("✅ $label Mere Games mein add ho gaya")
                    }
                    dlg.dismiss()
                }
                dlg.show()
            } catch (e: Exception) { toast("App list nahi khuli: ${e.message}") }
        })
        val pkgInput = EditText(this).apply {
            hint = "Ya package name likho (jaise com.roblox.client)"
            setHintTextColor(textDim); setTextColor(textMain); textSize = 14f
            setPadding(dp(12), dp(10), dp(12), dp(10)); background = glassChip()
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
        }
        myCard.addView(pkgInput)
        myCard.addView(ghostButton("➕ Package Name Se Add Karo") {
            val pkg = pkgInput.text.toString().trim()
            if (!Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$").matches(pkg)) { toast("Sahi package name likho Boss"); return@ghostButton }
            val label = try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) { pkg }
            val cur = myGames(); cur.add("$pkg|$label"); saveMyGames(cur)
            pkgInput.setText(""); refreshMyGames()
            status("✅ $label add ho gaya" + if (label == pkg) " (installed mile to tap pe khulega)" else "")
        })

        // ---- Gaming Toolkit ----
        val toolCard = card(root, "🧰 GAMING TOOLKIT")
        val trow1 = hRow(toolCard)
        trow1.addView(ghostButton("🔦 Flashlight") { toggleTorch() }, weight())
        trow1.addView(ghostButton("📶 WiFi Settings") { openSettings(Settings.ACTION_WIFI_SETTINGS) }, weight())
        trow1.addView(ghostButton("☀ Display") { openSettings(Settings.ACTION_DISPLAY_SETTINGS) }, weight())
        val trow2 = hRow(toolCard)
        trow2.addView(ghostButton("🔊 Sound") { openSettings(Settings.ACTION_SOUND_SETTINGS) }, weight())
        trow2.addView(ghostButton("📱 App Settings") {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")))
            } catch (e: Exception) { openSettings(Settings.ACTION_SETTINGS) }
        }, weight())
        trow2.addView(ghostButton("⚙ All Settings") { openSettings(Settings.ACTION_SETTINGS) }, weight())

        // ---- FPS overlay ----
        val fpsCard = card(root, "⚡ FPS COUNTER")
        fpsCard.addView(note("Overlay game ke upar FPS dikhayega. Sach ye hai: Android dusri game (Roblox) ka asli internal FPS kisi normal app ko nahi deta, isiliye ye display refresh-rate based estimate hai — screen kitni smooth chal rahi hai wo batata hai. Overlay ko drag karke kahin bhi rakho, long-press se band."))
        val row3 = hRow(fpsCard)
        row3.addView(goldButton("▶ FPS Overlay ON") { startOverlay() }, weight())
        row3.addView(ghostButton("⏹ OFF") {
            stopService(Intent(this, OverlayService::class.java)); toast("FPS overlay band")
        }, weight())

        // ---- Voice changer ----
        val voiceCard = card(root, "🎙 VOICE CHANGER")
        voiceCard.addView(note("Pehle record karo, effect chuno, play karo — save/share bhi hoga. Sach: koi normal app Roblox ke mic ke andar direct voice nahi badal sakti (Samsung wala system-level tha). Live mode mein changed voice speaker se niklegi; headphones lagao warna feedback (seeti) hogi."))
        val disabledFx = getSharedPreferences("yaga", MODE_PRIVATE)
            .getStringSet("disabled_effects", emptySet())!!
        var chipRow: LinearLayout? = null
        VoiceEffect.values().filter { it.name !in disabledFx }.forEachIndexed { i, fx ->
            if (i % 4 == 0) chipRow = hRow(voiceCard)
            val b = ghostButton(fx.label) { selectEffect(fx) }
            effectButtons.add(fx to b)
            chipRow!!.addView(b, weight())
        }
        recordBtn = goldButton("⏺ Record Karo") { toggleRecord() }
        voiceCard.addView(recordBtn)
        val row4 = hRow(voiceCard)
        row4.addView(ghostButton("▶ Play Effect") { playEffect() }, weight())
        row4.addView(ghostButton("💾 Save / Share") { saveAndShare() }, weight())
        liveBtn = ghostButton("🎧 Live Mode (headphones lagao)") { toggleLive() }
        voiceCard.addView(liveBtn)

        // ---- Gaali Bleep ----
        val bleepCard = card(root, "🔇 GAALI BLEEP (Auto Censor)")
        bleepCard.addView(note("TV jaisa bleep! Record karte time app tumhari awaaz sunke gaali wale words pehchanta hai (Hindi, English, Marathi, Punjabi, Bengali, Tamil, Telugu, Urdu, Spanish aur bahut si languages — native + Roman dono), phir un jagah pe beep laga deta hai. Sach: detection phone ke speech recognizer pe depend karta hai — language/accent ke hisaab se kabhi word miss ya galat pakad sakta hai, 100% perfect koi app nahi hota. Recognizer jis language mein strong hoga, utna sahi bleep hoga."))
        bleepEnabled = getSharedPreferences("yaga", MODE_PRIVATE).getBoolean("bleep_on", true)
        lateinit var bleepToggleBtn: Button
        fun refreshBleepToggle() {
            bleepToggleBtn.text = if (bleepEnabled)
                "🔇 GAALI BLEEP: ON ✅ (band karne ke liye dabao)"
            else "🔊 GAALI BLEEP: OFF ❌ (chalu karne ke liye dabao)"
        }
        bleepToggleBtn = goldButton("") {
            bleepEnabled = !bleepEnabled
            getSharedPreferences("yaga", MODE_PRIVATE).edit()
                .putBoolean("bleep_on", bleepEnabled).apply()
            refreshBleepToggle()
            status(if (bleepEnabled)
                "🔇 Gaali Bleep ON — kisi ko bhi gaali doge, kisi bhi language mein, beep lagega"
            else "Gaali Bleep OFF — ab beep nahi lagega")
        }
        bleepToggleBtn.textSize = 16f
        refreshBleepToggle()
        bleepCard.addView(bleepToggleBtn)
        bleepCard.addView(TextView(this).apply {
            text = "Bolne wali language chuno (recognizer isi mein sunega):"
            setTextColor(goldBright); textSize = 13.5f; setPadding(0, dp(10), 0, dp(2))
        })
        var langRow: LinearLayout? = null
        langOptions.forEachIndexed { i, (label, code) ->
            if (i % 4 == 0) langRow = hRow(bleepCard)
            val b = ghostButton(label) { selectBleepLang(code) }
            langButtons.add(b)
            langRow!!.addView(b, weight())
        }
        val customInput = EditText(this).apply {
            hint = "Apna word add karo (koi bhi language/script)"
            setHintTextColor(textDim); setTextColor(textMain); textSize = 14f
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = glassChip()
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
        }
        bleepCard.addView(customInput)
        val crow = hRow(bleepCard)
        crow.addView(goldButton("➕ Word Add Karo") {
            val w = customInput.text.toString().trim()
            if (w.isEmpty() || w.length > 64) { toast("Word 1-64 character ka rakho Boss"); return@goldButton }
            val set = customWords(); set.add(w); saveCustomWords(set)
            customInput.setText("")
            status("✅ '$w' bleep list mein add ho gaya — ab ye word bhi beep hoga")
        }, weight())
        crow.addView(ghostButton("🗑 Custom Saaf") {
            saveCustomWords(emptySet()); status("Custom words saaf ho gaye")
        }, weight())
        customWordsText = TextView(this).apply {
            setTextColor(textDim); textSize = 12.5f; setPadding(0, dp(8), 0, 0)
        }
        bleepCard.addView(customWordsText)
        transcriptInput = EditText(this).apply {
            hint = "Agar auto-detect miss kare: jo bola tha wo yahan likho (optional)"
            setHintTextColor(textDim); setTextColor(textMain); textSize = 14f
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = glassChip()
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
        }
        bleepCard.addView(transcriptInput)
        bleepCard.addView(goldButton("🔍 Scan Karo + Bleep Lagao") { scanAndBleep() })
        val brow = hRow(bleepCard)
        brow.addView(ghostButton("▶ Bleeped Play") { playBleeped() }, weight())
        brow.addView(ghostButton("💾 Bleeped Save/Share") { saveBleeped() }, weight())
        bleepCard.addView(Button(this).apply {
            text = "🔇 PUSH-TO-BLEEP (live mein dabaye rakho = beep)"
            setTextColor(Color.BLACK); textSize = 14f; typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            background = GradientDrawable().apply {
                colors = intArrayOf(Color.parseColor("#FF8A80"), Color.parseColor("#C62828"))
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
                cornerRadius = dp(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
            setOnTouchListener { _, ev ->
                manualBleep = ev.action == MotionEvent.ACTION_DOWN || ev.action == MotionEvent.ACTION_MOVE
                if (ev.action == MotionEvent.ACTION_UP || ev.action == MotionEvent.ACTION_CANCEL) manualBleep = false
                true
            }
        })
        bleepCard.addView(note("Live mode mein Gaali Bleep ON ho to awaaz ~2.5 second delay se niklegi (beta) taaki recognizer gaali pakad ke beep laga sake. Delay ki wajah se live baat-cheet mein thoda gap lagega. Push-to-Bleep hamesha kaam karega."))
        refreshCustomWordsText()

        // ---- Soundboard overlay ----
        val sbCard = card(root, "🎛 FLOATING SOUNDBOARD")
        sbCard.addView(note("Roblox khula ho tab bhi upar chhota panel rahega — Horn, Drum, Bell, Laser, Boing, Clap, Laugh aur tumhari recorded voice ek tap mein bajegi. Sach: sound speaker se bajega aur Roblox ka mic use pakdega (speaker-to-mic jugaad), ye mic injection nahi hai. Panel drag karke kahin bhi rakho, header tap = band. Pehle upar voice record + Play kar lo, phir 'Meri Voice' button wahi bajayega."))
        val row5 = hRow(sbCard)
        row5.addView(goldButton("▶ Soundboard ON") { startSoundboard() }, weight())
        row5.addView(ghostButton("⏹ OFF") {
            stopService(Intent(this, SoundboardService::class.java)); toast("Soundboard band")
        }, weight())


        // ---- Self-check / diagnostics ----
        val diagCard = card(root, "🩺 SELF-CHECK (Bug Detector)")
        diagCard.addView(note("App khud apni health check karega — permissions, mic, overlay, storage, saved games — Hinglish report milegi. Jo auto-fix ho sakta hai (cache saaf) wo khud kar dega, baaki ke liye sahi button bata dega."))
        val diagText = TextView(this).apply {
            setTextColor(textMain); textSize = 13.5f; setLineSpacing(0f, 1.35f)
            text = "Check chalane ke liye neeche wala button dabao Boss 👇"
        }
        diagCard.addView(diagText)
        diagCard.addView(goldButton("🩺 Self-Check Chalao + Auto-Fix") {
            val sb = StringBuilder()
            var ok = 0; var total = 0
            fun line(good: Boolean, txt: String) {
                total++; if (good) ok++
                sb.append(if (good) "✅ " else "⚠ ").append(txt).append("\n")
            }
            line(checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
                "Mic permission " + if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) "mil gayi hai" else "NAHI hai — Record dabane pe maangega")
            line(Settings.canDrawOverlays(this),
                "Overlay permission " + if (Settings.canDrawOverlays(this)) "ON hai (FPS/Soundboard chalega)" else "OFF hai — FPS Overlay ON dabane pe settings khulegi")
            val mic = try { newRecorder() } catch (e: Exception) { null }
            line(mic != null, if (mic != null) "Mic test pass — recording ho sakti hai" else "Mic test fail — permission do ya dusri app mic use kar rahi hai")
            try { mic?.release() } catch (e: Exception) {}
            val freeMb = try { StatFs(filesDir.path).availableBytes / (1024 * 1024) } catch (e: Exception) { -1L }
            line(freeMb > 200, "Storage free: ${if (freeMb >= 0) "$freeMb MB" else "pata nahi chala"}" + if (freeMb in 0..200) " — kam hai, Device Care se saaf karo" else "")
            val gamesCount = getSharedPreferences("yaga", MODE_PRIVATE)
                .getStringSet("my_games", emptySet())!!.size
            line(true, "Mere Games mein $gamesCount game saved hain")
            line(adminEnabled("admin_fps_enabled") && adminEnabled("admin_soundboard_enabled") && adminEnabled("admin_live_enabled"),
                "Admin toggles: FPS/Soundboard/Live " +
                if (adminEnabled("admin_fps_enabled") && adminEnabled("admin_soundboard_enabled") && adminEnabled("admin_live_enabled")) "sab ON" else "kuch OFF hain (Admin Panel se ON karo)")
            // auto-fix: cache saaf
            var freed = 0L
            try {
                fun sz(f: File?): Long = if (f == null || !f.exists()) 0 else
                    if (f.isDirectory) f.listFiles()?.sumOf { sz(it) } ?: 0 else f.length()
                freed = sz(cacheDir) + sz(externalCacheDir)
                cacheDir?.listFiles()?.forEach { it.deleteRecursively() }
                externalCacheDir?.listFiles()?.forEach { it.deleteRecursively() }
            } catch (e: Exception) {}
            sb.append("🧹 Auto-fix: app cache saaf kar diya (${freed / 1024} KB free)\n")
            sb.append("\nResult: $ok/$total check pass " + if (ok == total) "— sab perfect hai Boss 👑" else "— upar ⚠ wale fix karo")
            diagText.text = sb.toString()
            status("🩺 Self-check complete: $ok/$total pass")
        })

        // ---- Privacy & Security ----
        val privacyCard = card(root, "🛡 PRIVACY & SECURITY")
        privacyCard.addView(note(
            "Ye app 100% safe hai Boss — koi virus/malware nahi, koi tracking nahi, koi analytics nahi, koi third-party SDK nahi.\n\n" +
            "Permissions sirf ye hain:\n" +
            "• 🎙 Microphone — voice record/live effect/gaali detect ke liye (sirf jab tum dabao)\n" +
            "• 🪟 Overlay (optional) — FPS counter + soundboard game ke upar dikhane ke liye\n" +
            "• 🌐 Internet — SIRF latency test button dabane pe (1.1.1.1 se connect karke ms napta hai), aur kuch nahi bhejta\n\n" +
            "Tumhari voice phone se bahar kahin nahi jaati. Gaali detection phone ke apne speech recognizer se hota hai. Custom words aur theme sirf phone ke andar save hote hain. Koi accessibility permission nahi, koi data collection nahi."))

        // ---- Admin Panel (owner control) ----
        val adminCard = card(root, "👑 ADMIN PANEL")
        adminCard.addView(note("Boss ka full control room — PIN se khulta hai. Feature toggles, voice effects on/off, custom words, theme/language defaults, usage stats, settings export/import, sab yahin se."))
        adminCard.addView(goldButton("👑 Admin Panel Kholo") {
            startActivity(Intent(this, AdminActivity::class.java))
        })

        statusText = TextView(this).apply {
            text = "Ready hai Boss 👑"; setTextColor(goldBright); textSize = 14f
            gravity = Gravity.CENTER; setPadding(0, dp(14), 0, 0)
        }
        root.addView(statusText)
        root.addView(TextView(this).apply {
            text = "YAGA Game Booster v0.3.1 • Made for Boss"
            setTextColor(textDim); textSize = 11f; gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0)
        })

        setContentView(ScrollView(this).apply { background = glassBackdrop(); addView(root) })
        selectEffect(if (VoiceEffect.BABY.name !in disabledFx) VoiceEffect.BABY else VoiceEffect.values().firstOrNull { it.name !in disabledFx } ?: VoiceEffect.NORMAL)
        selectBleepLang(getSharedPreferences("yaga", MODE_PRIVATE).getString("bleep_locale", "hi-IN") ?: "hi-IN")
        startFpsMeter()
        refreshStats()
    }


    // ---------- iPhone-style liquid glass GUI ----------
    private fun glassBackdrop() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.parseColor("#2A0A3D"), bg, Color.parseColor("#0B1030"), Color.parseColor("#1A0530"))
    )
    private fun glassPanel() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.parseColor("#3DFFFFFF"), Color.parseColor("#1AFFFFFF"), Color.parseColor("#26B388FF"))
    ).apply {
        cornerRadius = dp(28).toFloat()
        setStroke(dp(1), Color.parseColor("#59FFFFFF"))
    }
    private fun glassChip() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.parseColor("#33FFFFFF"), Color.parseColor("#14FFFFFF"))
    ).apply {
        cornerRadius = dp(22).toFloat()
        setStroke(dp(1), Color.parseColor("#4DFFFFFF"))
    }

    // ---------- UI helpers ----------
    private fun card(parent: LinearLayout, title: String): LinearLayout {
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
        parent.addView(c)
        return c
    }

    private fun note(s: String) = TextView(this).apply {
        text = s; setTextColor(textDim); textSize = 12.5f; setLineSpacing(0f, 1.3f)
        setPadding(0, 0, 0, dp(10))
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
            colors = intArrayOf(Color.parseColor(theme.gradA), Color.parseColor(theme.gradB))
            orientation = GradientDrawable.Orientation.LEFT_RIGHT
            cornerRadius = dp(22).toFloat()
            setStroke(dp(1), Color.parseColor("#66FFFFFF"))
        }
        elevation = dp(4).toFloat()
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun ghostButton(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label; setTextColor(goldBright); textSize = 13.5f; isAllCaps = false
        background = glassChip()
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    private fun status(s: String) { handler.post { statusText.text = s } }

    // ---------- Stats / FPS ----------
    private fun startFpsMeter() {
        Choreographer.getInstance().postFrameCallback(object : Choreographer.FrameCallback {
            override fun doFrame(t: Long) {
                frameCount++
                if (lastFrameTime == 0L) lastFrameTime = t
                val elapsed = (t - lastFrameTime) / 1_000_000
                if (elapsed >= 1000) {
                    ownFps = (frameCount * 1000 / elapsed).toInt()
                    frameCount = 0; lastFrameTime = t
                }
                Choreographer.getInstance().postFrameCallback(this)
            }
        })
        handler.postDelayed(object : Runnable {
            override fun run() { refreshStats(); handler.postDelayed(this, 1000) }
        }, 1000)
    }

    private fun refreshStats() {
        try {
            val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo(); am.getMemoryInfo(mi)
            val ramUsed = (mi.totalMem - mi.availMem) / (1024 * 1024)
            val ramTotal = mi.totalMem / (1024 * 1024)
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeGb = stat.availableBytes / (1024.0 * 1024 * 1024)
            val totalGb = stat.totalBytes / (1024.0 * 1024 * 1024)
            val batt = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = batt?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batt?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val pct = if (level >= 0) level * 100 / scale else -1
            val charging = batt?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            val hz = try { display?.refreshRate ?: 60f } catch (e: Exception) { 60f }
            val tempC = (batt?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
            val cores = Runtime.getRuntime().availableProcessors()
            statsText.text =
                "🧠 RAM: $ramUsed MB / $ramTotal MB used\n" +
                "💾 Storage: %.1f GB free / %.1f GB\n".format(freeGb, totalGb) +
                "🔋 Battery: $pct%${if (charging) " (charging ⚡)" else ""}\n" +
                "🖥 Display: ${hz.toInt()}Hz  •  App FPS: $ownFps\n" +
                "🌡 Battery temp: %.1f°C  •  CPU cores: $cores  •  Android ${Build.VERSION.RELEASE}".format(tempC)
        } catch (e: Exception) {
            statsText.text = "Stats load nahi hue: ${e.message}"
        }
    }

    private var torchOn = false
    private fun toggleTorch() {
        try {
            val cm = getSystemService(CAMERA_SERVICE) as android.hardware.camera2.CameraManager
            val camId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: run { toast("Flashlight nahi mili"); return }
            torchOn = !torchOn
            cm.setTorchMode(camId, torchOn)
            status(if (torchOn) "🔦 Flashlight ON" else "Flashlight OFF")
        } catch (e: Exception) { toast("Flashlight error: ${e.message}") }
    }

    /** Asli latency: 1.1.1.1:443 se 3 baar connect karke average ms. */
    private fun testLatency() {
        status("📶 Latency test ho raha hai…")
        thread {
            val times = mutableListOf<Long>()
            repeat(3) {
                try {
                    val t0 = SystemClock.elapsedRealtime()
                    java.net.Socket().use { sock ->
                        sock.connect(java.net.InetSocketAddress("1.1.1.1", 443), 3000)
                    }
                    times.add(SystemClock.elapsedRealtime() - t0)
                } catch (e: Exception) {}
            }
            handler.post {
                if (times.isEmpty()) {
                    status("📶 Latency test fail — internet check karo Boss")
                } else {
                    val avg = times.average().toInt()
                    val quality = when {
                        avg < 40 -> "🔥 Ekdam solid, gaming ready!"
                        avg < 90 -> "✅ Achha hai, smooth chalega"
                        avg < 160 -> "⚠ Thoda lag aa sakta hai"
                        else -> "🐌 Slow hai Boss, WiFi ke paas jao"
                    }
                    status("📶 Latency: ${avg}ms (min ${times.min()}ms) — $quality")
                }
            }
        }
    }

    // ---------- Boost ----------
    private fun doBoost() {
        thread {
            var freed = 0L
            fun clear(dir: File?) {
                dir?.listFiles()?.forEach { f ->
                    if (f.isDirectory) clear(f)
                    freed += f.length(); f.delete()
                }
            }
            clear(cacheDir); clear(externalCacheDir)
            try {
                val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
                am.killBackgroundProcesses(packageName)
            } catch (e: Exception) {}
            System.gc()
            bumpStat("stat_boosts")
            val mb = freed / (1024.0 * 1024)
            handler.post {
                status("⚡ Boost done! %.1f MB cache saaf, memory free. Ab Roblox khelo Boss 🎮".format(mb))
                refreshStats()
            }
        }
    }

    private fun launchRoblox() {
        val intent = packageManager.getLaunchIntentForPackage("com.roblox.client")
        if (intent != null) startActivity(intent)
        else {
            toast("Roblox installed nahi mila, Play Store khol raha hoon")
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.roblox.client")))
            } catch (e: Exception) {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.roblox.client")))
            }
        }
    }

    private fun openDeviceCare() {
        val candidates = listOf(
            "com.samsung.android.lool" to "com.samsung.android.sm.ui.care.SmartManagerDashBoardActivity",
            "com.samsung.android.sm" to null,
            "com.samsung.android.lool" to null
        )
        for ((pkg, cls) in candidates) {
            try {
                val i = if (cls != null) Intent().setClassName(pkg, cls)
                        else packageManager.getLaunchIntentForPackage(pkg) ?: continue
                startActivity(i); return
            } catch (e: Exception) {}
        }
        toast("Device Care nahi mila, Settings khol raha hoon")
        openSettings(Settings.ACTION_SETTINGS)
    }

    private fun openSettings(vararg actions: String) {
        for (a in actions) {
            try { startActivity(Intent(a)); return } catch (e: Exception) {}
        }
    }

    private fun startOverlay() {
        if (!adminEnabled("admin_fps_enabled")) {
            toast("⚡ FPS Overlay Admin Panel se band hai Boss"); return
        }
        if (!Settings.canDrawOverlays(this)) {
            toast("Pehle overlay permission do Boss")
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            }
            status("Permission deke wapas aao, phir FPS Overlay ON dabao")
            return
        }
        startService(Intent(this, OverlayService::class.java))
        status("⚡ FPS overlay ON — game ke upar dikhega. Long-press se band hoga")
    }

    // ---------- Voice changer ----------
    private fun selectEffect(fx: VoiceEffect) {
        selectedEffect = fx
        effectButtons.forEach { (efx, b) ->
            val active = efx == fx
            b.setTextColor(if (active) Color.BLACK else goldBright)
            b.background = GradientDrawable().apply {
                if (active) colors = intArrayOf(Color.parseColor(theme.gradA), Color.parseColor(theme.gradB))
                else setColor(Color.parseColor("#1E1E2A"))
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#5A4A1A"))
            }
        }
    }

    private fun ensureMicPermission(): Boolean {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return true
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 101)
        toast("Mic permission do Boss, phir dobara dabao")
        return false
    }

    private fun newRecorder(): AudioRecord? {
        val minBuf = AudioRecord.getMinBufferSize(
            AudioFx.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return null
        return try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC, AudioFx.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2)
        } catch (e: SecurityException) { null }
    }

    private fun toggleRecord() {
        if (recording) { recording = false; return }
        if (!ensureMicPermission()) return
        if (live) toggleLive()
        val rec = newRecorder() ?: run { toast("Mic start nahi hua"); return }
        recording = true
        if (bleepEnabled) startRecognizer()
        recordBtn.text = "⏹ Recording… band karne ke liye dabao"
        status("🎙 Bol Boss, record ho raha hai… (max 60 sec)")
        thread {
            val chunks = mutableListOf<ShortArray>()
            var total = 0
            try {
                rec.startRecording()
                val buf = ShortArray(2048)
                val maxSamples = AudioFx.SAMPLE_RATE * 60
                while (recording && total < maxSamples) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n > 0) { chunks.add(buf.copyOf(n)); total += n }
                }
            } catch (e: Exception) {
                handler.post { toast("Recording error: ${e.message}") }
            } finally {
                try { rec.stop() } catch (e: Exception) {}
                rec.release()
            }
            val all = ShortArray(total)
            var off = 0
            for (c in chunks) { c.copyInto(all, off); off += c.size }
            if (total > 0) bumpStat("stat_recordings")
            recordedPcm = all
            bleepedPcm = null
            savedUri = null
            stopRecognizer()
            handler.post {
                recordBtn.text = "⏺ Record Karo"
                if (total > 0 && bleepEnabled && (wordEvents.isNotEmpty() || lastTranscript.isNotBlank())) {
                    scanAndBleep()
                } else {
                    status(if (total > 0) "✅ Record ho gaya (${total / AudioFx.SAMPLE_RATE} sec). Effect chuno aur Play dabao"
                           else "Kuch record nahi hua, dobara try karo")
                }
            }
        }
    }

    private fun playPcm(pcm: ShortArray) {
        thread {
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder()
                    .setSampleRate(AudioFx.SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(pcm.size * 2, 4096))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track.play()
            track.write(pcm, 0, pcm.size)
            // wait for playback to finish (approx)
            val durMs = pcm.size * 1000L / AudioFx.SAMPLE_RATE
            Thread.sleep(durMs + 200)
            try { track.stop() } catch (e: Exception) {}
            track.release()
        }
    }

    private fun playEffect() {
        val pcm = recordedPcm
        if (pcm == null || pcm.isEmpty()) { toast("Pehle record karo Boss"); return }
        status("▶ ${selectedEffect.label} effect baj raha hai…")
        val processed = AudioFx.process(pcm, selectedEffect)
        saveLastVoice(processed)
        playPcm(processed)
    }

    /** Soundboard ka 'Meri Voice' button yahi file bajata hai. */
    private fun saveLastVoice(pcm: ShortArray) {
        thread {
            try {
                val bytes = ByteArray(pcm.size * 2)
                for (i in pcm.indices) {
                    bytes[i * 2] = (pcm[i].toInt() and 0xFF).toByte()
                    bytes[i * 2 + 1] = ((pcm[i].toInt() shr 8) and 0xFF).toByte()
                }
                File(filesDir, "last_voice.pcm").writeBytes(bytes)
            } catch (e: Exception) {}
        }
    }

    private fun startSoundboard() {
        if (!adminEnabled("admin_soundboard_enabled")) {
            toast("🎛 Soundboard Admin Panel se band hai Boss"); return
        }
        if (!Settings.canDrawOverlays(this)) {
            toast("Pehle overlay permission do Boss")
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            }
            status("Permission deke wapas aao, phir Soundboard ON dabao")
            return
        }
        startService(Intent(this, SoundboardService::class.java))
        status("🎛 Soundboard ON — ab Roblox kholo, panel upar rahega")
    }

    private fun saveAndShare() {
        val pcm = recordedPcm
        if (pcm == null || pcm.isEmpty()) { toast("Pehle record karo Boss"); return }
        savePcm(pcm, selectedEffect.name.lowercase())
    }

    private fun savePcm(pcm: ShortArray, suffix: String) {
        thread {
            val processed = AudioFx.process(pcm, selectedEffect)
            val wav = AudioFx.toWavBytes(processed)
            val name = "YAGA-voice-$suffix-${System.currentTimeMillis()}.wav"
            var uri: Uri? = null
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, name)
                        put(MediaStore.Downloads.MIME_TYPE, "audio/wav")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/YAGA")
                    }
                    uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    uri?.let { contentResolver.openOutputStream(it)?.use { os -> os.write(wav) } }
                } else {
                    val dir = getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir
                    val f = File(dir, name); f.writeBytes(wav); uri = Uri.fromFile(f)
                }
            } catch (e: Exception) {
                handler.post { toast("Save fail: ${e.message}") }
            }
            savedUri = uri
            handler.post {
                if (uri != null) {
                    status("💾 Saved: Downloads/YAGA/$name")
                    try {
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "audio/wav"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(share, "YAGA voice share karo"))
                    } catch (e: Exception) { toast("Saved hai, share nahi khula") }
                }
            }
        }
    }

    // ---------- Gaali Bleep ----------
    private fun selectBleepLang(code: String) {
        bleepLocale = code
        getSharedPreferences("yaga", MODE_PRIVATE).edit()
            .putString("bleep_locale", code).apply()
        langButtons.forEachIndexed { i, b ->
            val active = langOptions[i].second == code && (i == 0 || langOptions[i - 1].second != code || code != "hi-IN")
            val isActive = langOptions[i].second == code && (code != "hi-IN" || i == 0)
            b.setTextColor(if (isActive) Color.BLACK else goldBright)
            b.background = GradientDrawable().apply {
                if (isActive) colors = intArrayOf(Color.parseColor(theme.gradA), Color.parseColor(theme.gradB))
                else setColor(Color.parseColor("#1E1E2A"))
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#5A4A1A"))
            }
        }
    }

    /** Speech recognizer chalao (record/live ke saath). Word kab suna, wo time note hota hai. */
    private fun startRecognizer() {
        handler.post {
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                    status("⚠ Is phone pe speech recognizer nahi hai — manual text se bleep karo")
                    return@post
                }
                wordEvents.clear(); lastTranscript = ""
                recogStartMs = SystemClock.elapsedRealtime()
                recognizer?.destroy()
                val sr = SpeechRecognizer.createSpeechRecognizer(this)
                recognizer = sr
                sr.setRecognitionListener(object : RecognitionListener {
                    override fun onResults(results: Bundle?) {
                        handleRecogText(results)
                        restartRecognizerIfNeeded()
                    }
                    override fun onPartialResults(partial: Bundle?) { handleRecogText(partial) }
                    override fun onError(error: Int) { restartRecognizerIfNeeded() }
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
                listenOnce(sr)
            } catch (e: Exception) {
                status("⚠ Recognizer start nahi hua: ${e.message} — manual text se bleep kar sakte ho")
            }
        }
    }

    private fun listenOnce(sr: SpeechRecognizer) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, bleepLocale)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, bleepLocale)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            // Gaali ko *** mein chhupane wala filter band, warna detect hi nahi hogi
            putExtra("android.speech.extra.DICTATION_MODE", false)
        }
        try { sr.startListening(intent) } catch (e: Exception) {}
    }

    private fun restartRecognizerIfNeeded() {
        if ((recording || live) && bleepEnabled) {
            handler.postDelayed({
                val sr = recognizer
                if (sr != null && (recording || live) && bleepEnabled) listenOnce(sr)
            }, 250)
        }
    }

    private fun stopRecognizer() {
        handler.post {
            try { recognizer?.stopListening() } catch (e: Exception) {}
            try { recognizer?.destroy() } catch (e: Exception) {}
            recognizer = null
        }
    }

    private fun handleRecogText(bundle: Bundle?) {
        val texts = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        val text = texts.maxByOrNull { it.length } ?: return
        if (text.length > lastTranscript.length) lastTranscript = text
        val nowMs = SystemClock.elapsedRealtime() - recogStartMs
        val custom = customWords()
        for (tok in GaaliBleep.normalize(text).split(' ')) {
            if (tok.isEmpty() || !GaaliBleep.isProfane(tok, custom)) continue
            val recent = wordEvents.any { it.first == tok && nowMs - it.second < 1800 }
            if (!recent) {
                wordEvents.add(tok to nowMs)
                // Live delayed mode ke liye window (recognizer thoda late sunta hai)
                liveBleepWindows.add((nowMs - 900)..(nowMs + 500))
                status("🔇 Gaali pakdi gayi — beep lagega")
            }
        }
    }

    private fun scanAndBleep() {
        val pcm = recordedPcm
        if (pcm == null || pcm.isEmpty()) { toast("Pehle record karo Boss"); return }
        val custom = customWords()
        val manual = transcriptInput.text.toString().trim()
        val hits: List<GaaliBleep.Hit>
        val source: String
        when {
            manual.isNotEmpty() -> {
                hits = GaaliBleep.estimateHits(pcm, manual, custom)
                source = "tumhare likhe text se (timing andaaz se)"
            }
            wordEvents.isNotEmpty() -> {
                hits = wordEvents.map { (w, t) ->
                    GaaliBleep.Hit(w, (t - 700).coerceAtLeast(0), t + 300)
                }
                source = "auto-detect se"
            }
            lastTranscript.isNotBlank() -> {
                hits = GaaliBleep.estimateHits(pcm, lastTranscript, custom)
                source = "auto transcript se (timing andaaz se)"
            }
            else -> {
                toast("Kuch detect nahi hua — Gaali Bleep ON karke record karo, ya jo bola wo text mein likho")
                return
            }
        }
        if (hits.isEmpty()) {
            bleepedPcm = pcm
            status("✅ Koi gaali detect nahi hui ($source). Agar boli thi to text likh ke dobara scan karo")
            return
        }
        bleepedPcm = GaaliBleep.bleep(pcm, hits)
        repeat(hits.size) { bumpStat("stat_beeps") }
        val masked = hits.map { it.word }.distinct()
            .joinToString(", ") { it.take(1) + "***" }
        status("🔇 ${hits.size} jagah beep lag gaya ($source): $masked — ab Bleeped Play dabao")
    }

    private fun playBleeped() {
        val pcm = bleepedPcm
        if (pcm == null) { toast("Pehle Scan Karo + Bleep Lagao dabao"); return }
        status("▶ Bleeped voice baj rahi hai (${selectedEffect.label} effect ke saath)…")
        val processed = AudioFx.process(pcm, selectedEffect)
        saveLastVoice(processed)
        playPcm(processed)
    }

    private fun saveBleeped() {
        val pcm = bleepedPcm
        if (pcm == null) { toast("Pehle Scan Karo + Bleep Lagao dabao"); return }
        savePcm(pcm, "bleeped")
    }

    private fun adminEnabled(key: String) =
        getSharedPreferences("yaga", MODE_PRIVATE).getBoolean(key, true)

    private fun bumpStat(key: String) {
        val pr = getSharedPreferences("yaga", MODE_PRIVATE)
        pr.edit().putInt(key, pr.getInt(key, 0) + 1).apply()
    }

    private fun toggleLive() {
        if (!live && !adminEnabled("admin_live_enabled")) {
            toast("🎧 Live Mode Admin Panel se band hai Boss"); return
        }
        if (live) {
            live = false
            stopRecognizer()
            liveBtn.text = "🎧 Live Mode (headphones lagao)"
            status("Live mode band")
            return
        }
        if (!ensureMicPermission()) return
        if (recording) { recording = false }
        val rec = newRecorder() ?: run { toast("Mic start nahi hua"); return }
        live = true
        liveBleepWindows.clear()
        if (bleepEnabled) startRecognizer()
        liveBtn.text = "⏹ Live ON hai — band karne ke liye dabao"
        status(if (bleepEnabled)
            "🎧 Live ${selectedEffect.label} + Gaali Bleep beta (~2.5s delay) — headphones lagao!"
        else "🎧 Live ${selectedEffect.label} — headphones zaroor lagao, warna seeti bajegi!")
        thread {
            val minOut = AudioTrack.getMinBufferSize(
                AudioFx.SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder()
                    .setSampleRate(AudioFx.SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(minOut, 4096))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            try {
                rec.startRecording(); track.play()
                val buf = ShortArray(1024)
                var phase = 0.0
                var beepPhase = 0L
                val streamStart = SystemClock.elapsedRealtime()
                val delayQueue = ArrayDeque<Pair<Long, ShortArray>>() // streamMs -> chunk
                fun emit(chunkMs: Long, chunk: ShortArray) {
                    val inWindow = liveBleepWindows.any { chunkMs in it }
                    if (manualBleep || (bleepEnabled && inWindow)) {
                        val beep = GaaliBleep.beepChunk(chunk.size, beepPhase)
                        beepPhase += chunk.size
                        track.write(beep, 0, beep.size)
                    } else {
                        val out = AudioFx.process(chunk, selectedEffect, phase)
                        phase += chunk.size
                        track.write(out, 0, out.size)
                    }
                }
                while (live) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n > 0) {
                        val nowMs = SystemClock.elapsedRealtime() - streamStart
                        if (bleepEnabled) {
                            // ~2.5s delay taaki recognizer gaali pakad sake (beta)
                            delayQueue.addLast(nowMs to buf.copyOf(n))
                            while (delayQueue.isNotEmpty() && nowMs - delayQueue.first().first >= 2500) {
                                val (cms, chunk) = delayQueue.removeFirst()
                                emit(cms, chunk)
                            }
                        } else {
                            emit(nowMs, buf.copyOf(n))
                        }
                    }
                }
            } catch (e: Exception) {
                handler.post { toast("Live error: ${e.message}") }
            } finally {
                try { rec.stop() } catch (e: Exception) {}
                rec.release()
                try { track.stop() } catch (e: Exception) {}
                track.release()
            }
        }
    }

    override fun onDestroy() {
        recording = false; live = false
        try { recognizer?.destroy() } catch (e: Exception) {}
        super.onDestroy()
    }
}
