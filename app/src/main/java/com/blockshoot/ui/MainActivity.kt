package com.blockshoot.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.blockshoot.core.*
import com.blockshoot.render.Skins

private const val ACCENT = 0xFFF2A33A.toInt()
private const val PANEL = 0xEE171B20.toInt()
private const val QUIET = 0xFF2A3038.toInt()
private const val MUTED = 0xFF9AA4AE.toInt()

class MainActivity : Activity(), SensorEventListener {
    private lateinit var prefs: Prefs
    private lateinit var sound: Sound
    private lateinit var surface: GLSurfaceView
    private lateinit var game: GameRenderer
    private lateinit var root: FrameLayout
    private lateinit var overlay: FrameLayout
    private val input = Input()
    private var hud: HudView? = null
    private var back: () -> Unit = { finish() }
    private var sensors: SensorManager? = null
    private var lastGyro = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        prefs = Prefs(this)
        sound = Sound(this)
        sound.volume = prefs.volume
        game = GameRenderer(assets, prefs, input, sound)
        surface = GLSurfaceView(this)
        surface.setEGLContextClientVersion(2)
        surface.setRenderer(game)
        applyQuality()
        root = FrameLayout(this)
        overlay = FrameLayout(this)
        root.addView(surface, MATCH_PARENT, MATCH_PARENT)
        root.addView(overlay, MATCH_PARENT, MATCH_PARENT)
        setContentView(root)
        sensors = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        showMenu()
    }

    /** Lower quality renders at a smaller resolution. */
    private fun applyQuality() {
        val scale = floatArrayOf(0.55f, 0.75f, 1f)[prefs.quality]
        val m = resources.displayMetrics
        val w = maxOf(m.widthPixels, m.heightPixels)
        val h = minOf(m.widthPixels, m.heightPixels)
        if (scale < 1f) surface.holder.setFixedSize((w * scale).toInt(), (h * scale).toInt())
        else surface.holder.setSizeFromLayout()
    }

    // ---------------------------------------------------------------- widgets

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(text: String, size: Float = 16f, color: Int = Color.WHITE, strong: Boolean = false) =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (strong) typeface = Typeface.DEFAULT_BOLD
        }

    private fun button(text: String, primary: Boolean = false, action: () -> Unit) =
        label(text, 16f, if (primary) 0xFF1A1205.toInt() else Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(9), dp(18), dp(9))
            background = GradientDrawable().apply {
                setColor(if (primary) ACCENT else QUIET)
                cornerRadius = dp(6).toFloat()
            }
            setOnClickListener { action() }
        }

    private fun column(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        for (v in views) addView(v, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(8) })
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        for (v in views) addView(v, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(8) })
    }

    /** A labelled set of exclusive choices. */
    private fun choice(title: String, options: List<String>, selected: Int, pick: (Int) -> Unit): View {
        val line = LinearLayout(this)
        val chips = ArrayList<TextView>()
        fun paint(active: Int) = chips.forEachIndexed { i, c ->
            (c.background as GradientDrawable).setColor(if (i == active) 0xFFE8EBEE.toInt() else QUIET)
            c.setTextColor(if (i == active) 0xFF14171A.toInt() else Color.WHITE)
        }
        options.forEachIndexed { i, text ->
            val chip = button(text) { paint(i); pick(i) }
            chip.textSize = 14f
            chip.setPadding(dp(12), dp(7), dp(12), dp(7))
            chips.add(chip)
            line.addView(chip, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(6) })
        }
        paint(selected)
        val scroll = android.widget.HorizontalScrollView(this)
        scroll.isHorizontalScrollBarEnabled = false
        scroll.addView(line)
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(label(title, 14f, MUTED), dp(130), WRAP_CONTENT)
            addView(scroll, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
    }

    private fun slider(title: String, key: String, value: Float, min: Float, max: Float, changed: () -> Unit = {}): View {
        val bar = SeekBar(this)
        bar.max = 100
        bar.progress = ((value - min) / (max - min) * 100).toInt()
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(b: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) { prefs.set(key, min + (max - min) * p / 100f); changed() }
            }
            override fun onStartTrackingTouch(b: SeekBar?) {}
            override fun onStopTrackingTouch(b: SeekBar?) {}
        })
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(label(title, 14f, MUTED), dp(130), WRAP_CONTENT)
            addView(bar, LinearLayout.LayoutParams(0, dp(32), 1f))
        }
    }

    private fun toggle(title: String, key: String, value: Boolean) =
        choice(title, listOf("Выкл", "Вкл"), if (value) 1 else 0) { prefs.set(key, it == 1) }

    private fun screen(content: View, width: Int = MATCH_PARENT, gravity: Int = Gravity.CENTER) {
        overlay.removeAllViews()
        overlay.addView(content, FrameLayout.LayoutParams(width, if (width == MATCH_PARENT) MATCH_PARENT else WRAP_CONTENT, gravity))
    }

    /** Full-screen page with a title, scrolling body and a back button. */
    private fun page(title: String, previous: () -> Unit, footer: View?, vararg body: View) {
        back = previous
        val header = row(button("Назад") { previous() }, label(title, 20f, Color.WHITE, true))
        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(column(*body))
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(PANEL)
            setPadding(dp(32), dp(14), dp(32), dp(14))
            isClickable = true
            addView(header)
            addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = dp(10) })
            if (footer != null) addView(footer, LinearLayout.LayoutParams(dp(220), WRAP_CONTENT).apply { gravity = Gravity.END })
        }
        screen(box)
    }

    // ---------------------------------------------------------------- menu

    private enum class Tab(val title: String) { HOME("Главная"), PLAY("Играть"), INVENTORY("Инвентарь"), SETTINGS("Настройки") }

    /** Menu frame: tabs on top, the 3D scene behind, page content below the tabs. */
    @SuppressLint("ClickableViewAccessibility")
    private fun shell(tab: Tab, view: MenuView, content: FrameLayout.() -> Unit) {
        game.stop()
        game.menuView = view
        hud = null
        back = if (tab == Tab.HOME) ({ finish() }) else ({ showMenu() })

        val page = FrameLayout(this)
        // Dragging the background turns the model.
        var lastX = 0f
        page.setOnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_MOVE) game.menuTurn += (e.x - lastX) * 0.012f
            lastX = e.x
            true
        }

        val tabs = LinearLayout(this)
        for (t in Tab.values()) {
            val item = label(t.title, 16f, if (t == tab) Color.WHITE else MUTED, true)
            item.gravity = Gravity.CENTER
            item.setPadding(dp(14), dp(12), dp(14), dp(9))
            val line = View(this)
            line.setBackgroundColor(if (t == tab) ACCENT else Color.TRANSPARENT)
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL
            cell.addView(item)
            cell.addView(line, MATCH_PARENT, dp(3))
            cell.setOnClickListener { open(t) }
            tabs.addView(cell, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }
        val bar = FrameLayout(this)
        bar.setBackgroundColor(PANEL)
        bar.addView(label("BlockShoot", 20f, Color.WHITE, true),
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER_VERTICAL or Gravity.START).apply { leftMargin = dp(24) })
        bar.addView(tabs, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))

        page.content()
        page.addView(bar, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
        screen(page)
    }

    private fun open(tab: Tab) = when (tab) {
        Tab.HOME -> showMenu()
        Tab.PLAY -> showPlay()
        Tab.INVENTORY -> showInventory()
        Tab.SETTINGS -> showSettings({ showMenu() })
    }

    private fun FrameLayout.place(view: View, gravity: Int, width: Int = WRAP_CONTENT, height: Int = WRAP_CONTENT) {
        addView(view, FrameLayout.LayoutParams(width, height, gravity).apply { setMargins(dp(24), dp(56), dp(24), dp(16)) })
    }

    private val teamTitles = listOf("1 на 1", "3 на 3", "5 на 5")

    private fun showMenu() {
        shell(Tab.HOME, MenuView.CENTER) {
            val match = column(
                label(prefs.map, 26f, Color.WHITE, true),
                label("${prefs.mode.title}, ${teamTitles[prefs.teamSize]}", 15f, MUTED)
            ).apply {
                setPadding(dp(18), dp(12), dp(18), dp(4))
                background = GradientDrawable().apply { setColor(PANEL); cornerRadius = dp(8).toFloat() }
                setOnClickListener { showPlay() }
            }
            val play = button("Играть", true) { startMatch() }
            play.textSize = 24f
            play.setPadding(dp(18), dp(16), dp(18), dp(16))
            place(column(match, play), Gravity.BOTTOM or Gravity.END, dp(230))
            place(label(Skins.agents[prefs.agent], 18f, Color.WHITE, true), Gravity.BOTTOM or Gravity.START)
        }
    }

    private fun panel(vararg views: View) = ScrollView(this).apply {
        isVerticalScrollBarEnabled = false
        isClickable = true
        background = GradientDrawable().apply { setColor(PANEL); cornerRadius = dp(8).toFloat() }
        addView(column(*views).apply { setPadding(dp(16), dp(14), dp(16), dp(6)) })
    }

    private fun showPlay() {
        shell(Tab.PLAY, MenuView.RIGHT) {
            val modes = Mode.values()
            val views = arrayListOf(
                choice("Режим", modes.map { it.title }, prefs.mode.ordinal) { prefs.set("mode", it); showPlay() },
                choice("Карта", Maps.names, Maps.names.indexOf(prefs.map)) { prefs.set("map", it) },
                choice("Боты", listOf("Новичок", "Обычный", "Опытный", "Эксперт"), prefs.difficulty) { prefs.set("difficulty", it) },
                choice("Команда", teamTitles, prefs.teamSize) { prefs.set("teamSize", it) }
            )
            if (prefs.mode == Mode.BOMB) views.add(choice("Сторона", Team.values().map { it.title }, prefs.side.ordinal) { prefs.set("side", it) })
            views.add(button("Начать матч", true) { startMatch() })
            val width = (resources.displayMetrics.widthPixels * 0.66f).toInt()
            place(panel(*views.toTypedArray()), Gravity.CENTER_VERTICAL or Gravity.START, width)
        }
    }

    private enum class Category(val title: String, vararg val kinds: Kind) {
        PISTOLS("Пистолеты", Kind.PISTOL), SMG("ПП", Kind.SMG), SHOTGUNS("Дробовики", Kind.SHOTGUN),
        RIFLES("Автоматы", Kind.RIFLE, Kind.MG), SNIPERS("Снайперские", Kind.SNIPER), KNIVES("Ножи"), AGENTS("Агенты")
    }

    private var category = Category.RIFLES

    /** Tile with a picture and a name; the equipped one is outlined. */
    private fun card(title: String, icon: String?, equipped: Boolean, action: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(8), dp(8), dp(8))
        background = GradientDrawable().apply {
            setColor(QUIET)
            cornerRadius = dp(6).toFloat()
            if (equipped) setStroke(dp(2), ACCENT)
        }
        if (icon != null) addView(ImageView(this@MainActivity).apply { setImageBitmap(Icons.get(this@MainActivity, icon)) }, MATCH_PARENT, dp(54))
        addView(label(title, 13f, Color.WHITE, true).apply { gravity = Gravity.CENTER }, MATCH_PARENT, WRAP_CONTENT)
        setOnClickListener { action() }
    }

    private fun grid(cards: List<View>, columns: Int) = column(*cards.chunked(columns).map { part ->
        LinearLayout(this).apply {
            for (i in 0 until columns) addView(part.getOrNull(i) ?: View(this@MainActivity),
                LinearLayout.LayoutParams(0, if (i < part.size) MATCH_PARENT else 0, 1f).apply { rightMargin = dp(8) })
        }
    }.toTypedArray())

    private fun chips(items: List<Pair<String, Boolean>>, pick: (Int) -> Unit): View {
        val line = LinearLayout(this)
        items.forEachIndexed { i, (title, active) ->
            val chip = button(title, active) { pick(i) }
            chip.textSize = 13f
            line.addView(chip, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(6) })
        }
        return android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(line) }
    }

    private fun showInventory() {
        val knives = category == Category.KNIVES
        val agents = category == Category.AGENTS
        val weapons = Weapon.values().filter { it.kind in category.kinds }
        val preview = game.menuWeapon?.takeIf { it in weapons }
            ?: weapons.firstOrNull { it == prefs.primary || it == prefs.secondary } ?: weapons.firstOrNull()
        game.menuWeapon = if (knives) Weapon.KNIFE else preview
        game.menuAgent = agents
        shell(Tab.INVENTORY, MenuView.WEAPON) {
            val cards: List<View> = when {
                knives -> Knife.values().map { k -> card(k.title, k.name, prefs.knife == k) { prefs.set("finish", k.ordinal); showInventory() } }
                agents -> Skins.agents.mapIndexed { i, name -> card(name, null, prefs.agent == i) { prefs.set("agent", i); showInventory() } }
                else -> weapons.map { w ->
                    card(w.title, w.name, w == prefs.primary || w == prefs.secondary) {
                        prefs.set(if (w.isPrimary) "gun1" else "gun2", w.ordinal)
                        game.menuWeapon = w
                        showInventory()
                    }
                }
            }
            val tabs = chips(Category.values().map { it.title to (it == category) }) { category = Category.values()[it]; showInventory() }
            val width = (resources.displayMetrics.widthPixels * 0.6f).toInt()
            place(panel(tabs, grid(cards, 3)), Gravity.START or Gravity.TOP, width, MATCH_PARENT)
            val shown = preview
            if (!knives && !agents && shown != null) {
                place(column(label(shown.title, 22f, Color.WHITE, true),
                    label("Урон ${shown.damage}${if (shown.pellets > 1) " x ${shown.pellets}" else ""}, магазин ${shown.magazine}", 14f, MUTED)),
                    Gravity.BOTTOM or Gravity.END, (resources.displayMetrics.widthPixels * 0.3f).toInt())
            }
        }
    }

    private fun showSettings(previous: () -> Unit) {
        page("Настройки", previous, null,
            button("Расположение кнопок") { showEditor(previous) },
            slider("Чувствительность", "sensitivity", prefs.sensitivity, 0.2f, 3f),
            slider("В прицеле", "adsSensitivity", prefs.adsSensitivity, 0.1f, 1.5f),
            toggle("Гироскоп", "gyro", prefs.gyro),
            slider("Сила гироскопа", "gyroSensitivity", prefs.gyroSensitivity, 0.2f, 3f),
            toggle("Автоогонь", "autoFire", prefs.autoFire),
            toggle("Помощь прицела", "aimAssist", prefs.aimAssist),
            choice("Перекрестие", listOf("Зелёное", "Белое", "Жёлтое", "Голубое", "Красное"), prefs.crosshairColor) { prefs.set("crosshairColor", it) },
            slider("Размер прицела", "crosshairSize", prefs.crosshairSize, 0.4f, 2.5f),
            choice("Графика", listOf("Низкая", "Средняя", "Высокая"), prefs.quality) { prefs.set("quality", it); applyQuality() },
            toggle("Показывать FPS", "showFps", prefs.showFps),
            slider("Громкость", "volume", prefs.volume, 0f, 1f) { sound.volume = prefs.volume })
    }

    private fun showEditor(previous: () -> Unit) {
        back = { showSettings(previous) }
        val editor = LayoutEditor(this, prefs)
        val bar = row(
            button("Меньше") { editor.resize(0.9f) },
            button("Больше") { editor.resize(1.1f) },
            button("Прозрачнее") { editor.fade(-0.1f) },
            button("Ярче") { editor.fade(0.1f) },
            button("Сбросить") { editor.resetAll() },
            button("Готово", true) { showSettings(previous) }
        )
        val page = FrameLayout(this)
        page.addView(editor, MATCH_PARENT, MATCH_PARENT)
        page.addView(bar, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(8) })
        screen(page)
    }

    // ---------------------------------------------------------------- match

    private fun startMatch() {
        val config = MatchConfig(
            mode = prefs.mode, map = prefs.map, teamSize = intArrayOf(1, 3, 5)[prefs.teamSize],
            difficulty = prefs.difficulty, side = prefs.side, primary = prefs.primary, secondary = prefs.secondary)
        game.start(Match(config))
        hud = HudView(this, prefs, input, game,
            onBuy = { showBuy() }, onPause = { showPause() }, onEnd = { showMenu() })
        resumeMatch()
    }

    private fun resumeMatch() {
        val view = hud ?: return showMenu()
        game.paused = false
        back = { showPause() }
        screen(view)
    }

    private fun showPause() {
        hud?.releaseAll()
        game.paused = true
        back = { resumeMatch() }
        val menu = column(
            label("Пауза", 22f, Color.WHITE, true),
            button("Продолжить", true) { resumeMatch() },
            button("Настройки") { showSettings({ showPause() }) },
            button("Выйти из матча") { showMenu() }
        ).apply { setBackgroundColor(PANEL); setPadding(dp(24), dp(16), dp(24), dp(16)) }
        screen(menu, dp(280))
    }

    /** Free weapon choice during a match. */
    private fun showBuy(selected: Category = Category.RIFLES) {
        hud?.releaseAll()
        val match = game.match ?: return
        back = { resumeMatch() }
        val sniperOnly = match.config.mode == Mode.SNIPER
        val list = Category.values().filter {
            it.kinds.isNotEmpty() && (!sniperOnly || it == Category.SNIPERS || it == Category.PISTOLS)
        }
        val current = if (selected in list) selected else Category.SNIPERS
        val cards = Weapon.values().filter { it.kind in current.kinds }.map { w ->
            card(w.title, w.name, false) { game.act { m -> m.choose(w) }; resumeMatch() }
        }
        // The match keeps running, so close the list when choosing is no longer allowed.
        val tick = object : Runnable {
            override fun run() {
                val view = overlay.getChildAt(0) ?: return
                if (view.tag !== this) return
                if (game.snapshot?.canChoose == false) resumeMatch() else view.postDelayed(this, 150)
            }
        }
        page("Выбор оружия", { resumeMatch() }, null,
            chips(list.map { it.title to (it == current) }) { showBuy(list[it]) },
            grid(cards, 4))
        overlay.getChildAt(0).tag = tick
        overlay.getChildAt(0).post(tick)
    }

    // ---------------------------------------------------------------- system

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = back()

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        }
    }

    override fun onResume() {
        super.onResume()
        surface.onResume()
        sensors?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let { sensors?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    override fun onPause() {
        sensors?.unregisterListener(this)
        if (game.match != null && !game.paused) showPause()
        surface.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        sound.release()
        super.onDestroy()
    }

    override fun onSensorChanged(event: SensorEvent) {
        val dt = (event.timestamp - lastGyro) / 1e9f
        lastGyro = event.timestamp
        if (!prefs.gyro || game.match == null || game.paused || dt <= 0f || dt > 0.1f) return
        // Landscape swaps the device axes; the sign depends on which way it is rotated.
        @Suppress("DEPRECATION")
        val flip = if (windowManager.defaultDisplay.rotation == Surface.ROTATION_270) -1f else 1f
        val k = prefs.gyroSensitivity * dt
        input.look(event.values[0] * k * flip, -event.values[1] * k * flip)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
