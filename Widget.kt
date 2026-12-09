package com.example.lessonwidget

import android.app.Activity
import android.app.DatePickerDialog
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.widget.RemoteViews
import android.widget.Button
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class Lesson(val start: Int, val end: Int, val name: String, val room: String, val icon: String)

private fun mins(s: String): Int { val p = s.split(":"); return p[0].toInt() * 60 + p[1].toInt() }
private fun les(a: String, b: String, name: String, room: String, icon: String) =
    Lesson(mins(a), mins(b), name, room, icon)

// Расписание по дням недели: 1 = понедельник ... 5 = пятница.
// Чтобы поменять кабинет или время, правь строки ниже.
object Schedule {
    private const val DE = "111"
    private const val EN = "208а/211/212"
    private const val GYM = "Большой зал"

    val days: Map<Int, List<Lesson>> = mapOf(
        1 to listOf(
            les("08:00", "08:35", "Классный час", "207", "🏫"),
            les("08:40", "09:15", "География", "104", "🌍"),
            les("09:25", "10:00", "Русский язык", "210", "📖"),
            les("10:10", "10:45", "Практикум по русскому", "210", "✏️"),
            les("10:55", "11:30", "Биология", "101", "🧬"),
            les("11:35", "12:10", "Худ. труд", "100", "🎨"),
            les("12:15", "12:50", "Немецкий", DE, "🇩🇪"),
            les("12:55", "13:30", "Немецкий", DE, "🇩🇪")
        ),
        2 to listOf(
            les("08:00", "08:40", "Информатика и ИИ", "201", "💻"),
            les("08:45", "09:25", "Физика", "301", "⚛️"),
            les("09:35", "10:15", "Химия", "302/305", "🧪"),
            les("10:30", "11:10", "Немецкий", "304", "🇩🇪"),
            les("11:20", "12:00", "Физкультура", GYM, "🏀"),
            les("12:15", "12:55", "Физкультура", GYM, "🏀"),
            les("13:00", "13:40", "Алгебра", "207", "➗"),
            les("13:45", "14:25", "Алгебра", "207", "➗")
        ),
        3 to listOf(
            les("08:00", "08:40", "Алгебра", "207", "➗"),
            les("08:45", "09:25", "Русская литература", "210", "📚"),
            les("09:35", "10:15", "Русская литература", "210", "📚"),
            les("10:30", "11:10", "Казахский язык и лит.", "102", "📝"),
            les("11:25", "12:05", "Английский", EN, "🇬🇧"),
            les("12:10", "12:50", "История Казахстана", "306", "🏛️"),
            les("13:00", "13:40", "История Казахстана", "306", "🏛️")
        ),
        4 to listOf(
            les("08:00", "08:40", "Физкультура", GYM, "🏀"),
            les("08:45", "09:25", "Русский язык", "210", "📖"),
            les("09:35", "10:15", "Всемирная история", "306", "🏛️"),
            les("10:30", "11:10", "География", "104", "🌍"),
            les("11:25", "12:05", "Физика", "301", "⚛️"),
            les("12:10", "12:50", "Казахский язык и лит.", "304", "📝"),
            les("13:00", "13:40", "Немецкий", DE, "🇩🇪"),
            les("13:45", "14:25", "Личная безопасность", "304", "🦺")
        ),
        5 to listOf(
            les("08:00", "08:40", "Биология", "101", "🧬"),
            les("08:45", "09:25", "Английский", EN, "🇬🇧"),
            les("09:35", "10:15", "Геометрия", "207", "📐"),
            les("10:30", "11:10", "Геометрия", "207", "📐"),
            les("11:25", "12:05", "Химия", "302/305", "🧪"),
            les("12:10", "12:50", "Немецкий (грамматика)", DE, "🇩🇪"),
            les("13:00", "13:40", "Казахский язык и лит.", "304", "📝")
        )
    )
}

private val WEEKDAY = mapOf(
    1 to "В понедельник", 2 to "Во вторник", 3 to "В среду", 4 to "В четверг", 5 to "В пятницу"
)

private fun fmt(m: Int) = "${m / 60}:${"%02d".format(m % 60)}"
private fun roomText(r: String) = if (r.any { it.isDigit() }) "каб. $r" else r

// У каждой перемены собственная настройка: день недели + номер урока, после которого она идёт.
private fun breakKey(day: Int, afterLessonIndex: Int) = "break_${day}_${afterLessonIndex}"

private fun breakMinutes(
    p: android.content.SharedPreferences,
    day: Int,
    afterLessonIndex: Int,
    defaultMinutes: Int
): Int {
    val value = p.getInt(breakKey(day, afterLessonIndex), defaultMinutes)
    return if (value in listOf(5, 10, 15, 20, 25, 30)) value else defaultMinutes
}

private fun resolve(now: LocalDateTime): Triple<String, List<Lesson>, LocalDate> {
    val nowMin = now.hour * 60 + now.minute
    for (i in 0..7) {
        val d = now.toLocalDate().plusDays(i.toLong())
        val all = Schedule.days[d.dayOfWeek.value] ?: continue
        val rest = if (i == 0) all.filter { it.end > nowMin } else all
        if (rest.isEmpty()) continue
        val label = when {
            i == 0 && rest.first().start <= nowMin -> "Идёт сейчас"
            i == 0 -> "Сегодня"
            i == 1 -> "Завтра"
            else -> "Выходные"
        }
        return Triple(label, rest, d)
    }
    return Triple("", emptyList(), now.toLocalDate())
}

private val BGS = intArrayOf(R.drawable.widget_bg, R.drawable.bg_blue, R.drawable.bg_green, R.drawable.bg_purple, R.drawable.bg_dark)
private val ACCENTS = arrayOf("#FFD27A", "#9FD3FF", "#B8F0A8", "#E2B8FF", "#FFD27A")

class LessonWidget : AppWidgetProvider() {
    companion object { const val TICK = "com.example.lessonwidget.TICK" }

    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        val rv = build(c)
        for (id in ids) mgr.updateAppWidget(id, rv)
        scheduleNext(c)
    }

    override fun onReceive(c: Context, i: Intent) {
        super.onReceive(c, i)
        if (i.action == TICK) {
            val mgr = AppWidgetManager.getInstance(c)
            onUpdate(c, mgr, mgr.getAppWidgetIds(ComponentName(c, LessonWidget::class.java)))
        }
    }

    private fun build(c: Context): RemoteViews {
        val rv = RemoteViews(c.packageName, R.layout.widget)
        val now = LocalDateTime.now()
        val (label, list, date) = resolve(now)
        val p = c.getSharedPreferences("w", Context.MODE_PRIVATE)
        val th = p.getInt("theme", 0).coerceIn(0, BGS.size - 1)
        rv.setInt(R.id.root, "setBackgroundResource", BGS[th])
        rv.setTextColor(R.id.day, Color.parseColor(ACCENTS[th]))
        rv.setViewVisibility(R.id.note, if (p.getLong("const", -1L) == date.toEpochDay()) View.VISIBLE else View.GONE)
        rv.setTextViewText(R.id.note, "⚖️ Основы конституции, 306")
        val ids = intArrayOf(R.id.n1, R.id.n2, R.id.n3)
        if (list.isEmpty()) {
            rv.setTextViewText(R.id.name, "Уроков нет")
            rv.setViewVisibility(R.id.breakTime, View.GONE)
            for (v in ids) rv.setViewVisibility(v, View.GONE)
            return rv
        }
        val cur = list.first()
        rv.setTextViewText(R.id.icon, cur.icon)
        rv.setTextViewText(R.id.name, cur.name)
        rv.setTextViewText(R.id.room, roomText(cur.room))
        rv.setTextViewText(R.id.time, "${fmt(cur.start)} – ${fmt(cur.end)}")
        rv.setTextViewText(R.id.day, label)

        // Показываем длительность ближайшей перемены: после текущего урока
        // либо перед следующим уроком, если урок сейчас ещё не начался.
        val fullDay = Schedule.days[date.dayOfWeek.value].orEmpty()
        val currentIndex = fullDay.indexOfFirst { it.start == cur.start && it.end == cur.end }
        val nowMin = now.hour * 60 + now.minute
        val breakAfterIndex = when {
            date != now.toLocalDate() || currentIndex < 0 -> -1
            nowMin < cur.start -> currentIndex - 1
            else -> currentIndex
        }
        val showBreak = breakAfterIndex >= 0 && breakAfterIndex < fullDay.lastIndex
        rv.setViewVisibility(R.id.breakTime, if (showBreak) View.VISIBLE else View.GONE)
        if (showBreak) {
            val previousLesson = fullDay[breakAfterIndex]
            val nextLesson = fullDay[breakAfterIndex + 1]
            val timetableGap = (nextLesson.start - previousLesson.end).coerceAtLeast(0)
            val duration = breakMinutes(p, date.dayOfWeek.value, breakAfterIndex, timetableGap)
            rv.setTextViewText(R.id.breakTime, "☕ Перемена: $duration минут")
        }

        val rest = list.drop(1).take(5)
        for (k in ids.indices) {
            if (k < rest.size) {
                val l = rest[k]
                val t = "${l.icon} ${l.name}\n${fmt(l.start)} · ${roomText(l.room)}"
                val sp = SpannableStringBuilder(t)
                sp.setSpan(StyleSpan(Typeface.BOLD), 0, t.indexOf('\n'), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                rv.setViewVisibility(ids[k], View.VISIBLE)
                rv.setTextViewText(ids[k], sp)
            } else rv.setViewVisibility(ids[k], View.GONE)
        }
        return rv
    }

    private fun scheduleNext(c: Context) {
        val now = LocalDateTime.now()
        val nowMin = now.hour * 60 + now.minute
        val today = Schedule.days[now.dayOfWeek.value].orEmpty()
        val next = today.flatMap { listOf(it.start, it.end) }.filter { it > nowMin }.minOrNull()
        val base = now.toLocalDate().atStartOfDay()
        val at = if (next != null) base.plusMinutes(next.toLong()) else base.plusDays(1).plusMinutes(1)
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pi = PendingIntent.getBroadcast(
            c, 0, Intent(c, LessonWidget::class.java).setAction(TICK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
            .setAndAllowWhileIdle(AlarmManager.RTC, ms, pi)
    }
}

class MainActivity : Activity() {
    private fun refresh() {
        sendBroadcast(Intent(this, LessonWidget::class.java).setAction(LessonWidget.TICK))
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val p = getSharedPreferences("w", MODE_PRIVATE)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(48, 96, 48, 48)
        fun label(s: String) = TextView(this).apply { text = s; textSize = 16f; setPadding(0, 24, 0, 8) }

        root.addView(label("Добавь виджет «Расписание»: долгое нажатие на главном экране → Виджеты.\n\nЦвет виджета:"))
        listOf("Коричневый", "Синий", "Зелёный", "Фиолетовый", "Тёмный").forEachIndexed { i, n ->
            root.addView(Button(this).apply {
                text = n
                setOnClickListener { p.edit().putInt("theme", i).apply(); refresh() }
            })
        }

        root.addView(label("\nНастройка перемен по расписанию:"))
        val breakOptions = listOf(5, 10, 15, 20, 25, 30)
        for (day in 1..5) {
            val lessons = Schedule.days[day].orEmpty()
            if (lessons.size < 2) continue

            root.addView(label(WEEKDAY[day] ?: "День $day"))
            for (index in 0 until lessons.lastIndex) {
                val first = lessons[index]
                val second = lessons[index + 1]
                val gap = (second.start - first.end).coerceAtLeast(0)
                root.addView(label("Перемена №${index + 1} — после урока ${index + 1} (${fmt(first.end)}–${fmt(second.start)}; по расписанию $gap мин.)"))

                val spinner = Spinner(this)
                val adapter = ArrayAdapter(
                    this,
                    android.R.layout.simple_spinner_item,
                    breakOptions.map { "$it минут" }
                ).apply {
                    setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                }
                spinner.adapter = adapter

                val defaultGap = (second.start - first.end).coerceAtLeast(0)
                val saved = p.getInt(breakKey(day, index), defaultGap)
                spinner.setSelection(breakOptions.indexOf(saved).takeIf { it >= 0 } ?: breakOptions.indexOf(defaultGap).coerceAtLeast(0))
                spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                    override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit

                    override fun onItemSelected(
                        parent: android.widget.AdapterView<*>?,
                        view: View?,
                        position: Int,
                        id: Long
                    ) {
                        p.edit().putInt(breakKey(day, index), breakOptions[position]).apply()
                        refresh()
                    }
                }
                root.addView(spinner)
            }
        }

        val info = label("")
        fun showInfo() {
            val d = p.getLong("const", -1L)
            info.text = "Основы конституции: " + if (d < 0) "дата не выбрана" else LocalDate.ofEpochDay(d).toString()
        }
        showInfo()
        root.addView(info)
        root.addView(Button(this).apply {
            text = "Выбрать дату основ конституции"
            setOnClickListener {
                val n = LocalDate.now()
                DatePickerDialog(this@MainActivity, { _, y, m, d ->
                    p.edit().putLong("const", LocalDate.of(y, m + 1, d).toEpochDay()).apply()
                    showInfo(); refresh()
                }, n.year, n.monthValue - 1, n.dayOfMonth).show()
            }
        })
        root.addView(Button(this).apply {
            text = "Сбросить дату"
            setOnClickListener { p.edit().remove("const").apply(); showInfo(); refresh() }
        })
        setContentView(ScrollView(this).apply { addView(root) })
    }
}
