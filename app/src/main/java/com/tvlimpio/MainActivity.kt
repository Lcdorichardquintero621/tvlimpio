package com.tvlimpio

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.UiModeManager
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import java.io.File
import java.io.FileOutputStream
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var info: TextView
    private lateinit var grid: GridLayout
    private lateinit var btnEditar: Button
    private lateinit var raiz: LinearLayout
    private var editando = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun prefs() = getSharedPreferences("tv", Context.MODE_PRIVATE)
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F1419"))
            setPadding(dp(48), dp(32), dp(48), dp(24))
        }

        val reloj = TextClock(this).apply {
            format24Hour = "HH:mm"; format12Hour = "HH:mm"
            textSize = 56f; setTextColor(Color.WHITE)
        }
        val fecha = TextClock(this).apply {
            format24Hour = "EEEE d 'de' MMMM"; format12Hour = "EEEE d 'de' MMMM"
            textSize = 20f; setTextColor(Color.parseColor("#9AA7B5"))
        }
        info = TextView(this).apply {
            textSize = 16f; setTextColor(Color.parseColor("#9AA7B5"))
            setPadding(0, dp(8), 0, dp(16))
        }

        val fila = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fila.addView(boton("Optimizar") { optimizar() })
        fila.addView(boton("Animaciones rápidas") { animaciones() })
        fila.addView(boton("Gestionar apps") { abrir(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, Settings.ACTION_SETTINGS) })
        fila.addView(boton("Actualizar sistema") {
            abrir("android.settings.SYSTEM_UPDATE_SETTINGS", Settings.ACTION_DEVICE_INFO_SETTINGS, Settings.ACTION_SETTINGS)
        })
        btnEditar = boton("Editar apps") {
            editando = !editando
            btnEditar.text = if (editando) "Terminar" else "Editar apps"
            if (editando) toast("Pulsa una app para ocultarla o mostrarla")
            cargarApps()
        }
        fila.addView(btnEditar)

        val fila2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        fila2.addView(boton("Desactivar apps (root)") { desactivarApps() })
        fila2.addView(boton("Reactivar apps") { reactivarApps() })
        fila2.addView(boton("Limpiar caché (root)") { limpiarCache() })
        fila2.addView(boton("Tema") { tema() })
        fila2.addView(boton("Ajustes") { abrir(Settings.ACTION_SETTINGS) })

        val cols = ((resources.displayMetrics.widthPixels - dp(96)) / dp(162)).coerceAtLeast(3)
        grid = GridLayout(this).apply { columnCount = cols }
        val scroll = ScrollView(this).apply {
            addView(grid)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ).apply { topMargin = dp(16) }
        }

        root.addView(reloj)
        root.addView(fecha)
        // Los botones quedan escondidos; solo se ve un botón "Menú"
        val barras = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        barras.addView(info)
        barras.addView(fila)
        barras.addView(fila2)

        val fila3 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        val btnInfo = boton("Info del dispositivo") { infoDispositivo() }
        btnInfo.layoutParams = LinearLayout.LayoutParams(dp(260), dp(56)).apply {
            setMargins(dp(4), 0, dp(4), 0)
        }
        fila3.addView(btnInfo)
        barras.addView(fila3)

        val btnMenu = boton("Menú") { }
        btnMenu.layoutParams = LinearLayout.LayoutParams(dp(180), dp(48)).apply { topMargin = dp(8) }
        btnMenu.setOnClickListener {
            val abierto = barras.visibility == View.VISIBLE
            barras.visibility = if (abierto) View.GONE else View.VISIBLE
            btnMenu.text = if (abierto) "Menú" else "Cerrar menú"
        }

        root.addView(btnMenu)
        root.addView(barras)
        root.addView(scroll)
        raiz = root
        setContentView(root)
        aplicarTema()
    }

    override fun onResume() {
        super.onResume()
        actualizarInfo()
        cargarApps()
    }

    // En un launcher, "Atrás" no debe cerrar la pantalla de inicio
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {}

    private fun fondo(v: View, foco: Boolean, normal: String = "#1E2733") {
        v.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(Color.parseColor(if (foco) acento() else normal))
        }
    }

    private fun boton(t: String, f: () -> Unit): Button = Button(this).apply {
        text = t; isAllCaps = false; textSize = 16f
        setTextColor(Color.WHITE)
        fondo(this, false)
        setOnFocusChangeListener { v, h -> fondo(v, h) }
        setOnClickListener { f() }
        layoutParams = LinearLayout.LayoutParams(0, dp(56), 1f).apply {
            setMargins(dp(4), 0, dp(4), 0)
        }
    }

    private fun cargarApps() {
        grid.removeAllViews()
        val ocultas = prefs().getStringSet("ocultas", emptySet())!!
        val pm = packageManager
        val vistas = HashSet<String>()
        val lista = ArrayList<ResolveInfo>()
        for (cat in listOf(Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER)) {
            val i = Intent(Intent.ACTION_MAIN).addCategory(cat)
            for (r in pm.queryIntentActivities(i, 0)) {
                val p = r.activityInfo.packageName
                if (p != packageName && vistas.add(p)) lista.add(r)
            }
        }
        lista.sortBy { it.loadLabel(pm).toString().lowercase() }

        for (r in lista) {
            val pkg = r.activityInfo.packageName
            val oculta = ocultas.contains(pkg)
            if (oculta && !editando) continue

            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                isFocusable = true; isClickable = true
                alpha = if (oculta) 0.35f else 1f
                setPadding(dp(8), dp(12), dp(8), dp(12))
                fondo(this, false, "#00000000")
                setOnFocusChangeListener { v, h -> fondo(v, h, "#00000000") }
                addView(ImageView(context).apply {
                    setImageDrawable(r.loadIcon(pm))
                    layoutParams = LinearLayout.LayoutParams(dp(64), dp(64))
                })
                addView(TextView(context).apply {
                    text = r.loadLabel(pm); textSize = 14f
                    setTextColor(Color.WHITE); gravity = Gravity.CENTER
                    maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, dp(8), 0, 0)
                })
                setOnClickListener {
                    if (editando) alternarOculta(pkg) else lanzar(pkg)
                }
                setOnLongClickListener { alternarOculta(pkg); true }
                layoutParams = GridLayout.LayoutParams().apply {
                    width = dp(150)
                    height = GridLayout.LayoutParams.WRAP_CONTENT
                    setMargins(dp(6), dp(6), dp(6), dp(6))
                }
            }
            grid.addView(tile)
        }
    }

    private fun lanzar(pkg: String) {
        val i = packageManager.getLeanbackLaunchIntentForPackage(pkg)
            ?: packageManager.getLaunchIntentForPackage(pkg)
        if (i != null) startActivity(i) else toast("No se pudo abrir")
    }

    private fun alternarOculta(pkg: String) {
        val s = HashSet(prefs().getStringSet("ocultas", emptySet())!!)
        if (!s.add(pkg)) s.remove(pkg)
        prefs().edit().putStringSet("ocultas", s).apply()
        cargarApps()
    }

    private fun libre(am: ActivityManager): Long {
        val m = ActivityManager.MemoryInfo()
        am.getMemoryInfo(m)
        return m.availMem
    }

    private fun actualizarInfo() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val m = ActivityManager.MemoryInfo()
        am.getMemoryInfo(m)
        val st = StatFs(Environment.getDataDirectory().path)
        val gb = st.availableBytes / 1073741824.0
        info.text = "RAM libre: ${m.availMem / 1048576} MB de ${m.totalMem / 1048576} MB     |     " +
                "Almacenamiento libre: " + String.format("%.1f", gb) + " GB"
    }

    private fun optimizar() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val antes = libre(am)
        for (a in packageManager.getInstalledApplications(0)) {
            if (a.packageName == packageName) continue
            try { am.killBackgroundProcesses(a.packageName) } catch (e: Exception) { }
        }
        Handler(Looper.getMainLooper()).postDelayed({
            val dif = maxOf(libre(am) - antes, 0L)
            actualizarInfo()
            toast("Listo. Memoria liberada: ${dif / 1048576} MB")
        }, 1500)
    }

    private fun animaciones() {
        try {
            for (k in listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")) {
                Settings.Global.putFloat(contentResolver, k, 0.5f)
            }
            toast("Animaciones reducidas")
        } catch (e: SecurityException) {
            toast("Falta dar el permiso por ADB (paso 6 de la guía)")
        }
    }

    // ---------- Información del dispositivo ----------

    private fun aGb(b: Long): String = String.format("%.1f", b / 1073741824.0) + " GB"

    private fun esRoot(): Boolean = listOf(
        "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/system/sbin/su"
    ).any { File(it).exists() }

    private fun tipoSistema(): String {
        val pm = packageManager
        val ui = (getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType
        val esTV = ui == Configuration.UI_MODE_TYPE_TELEVISION || pm.hasSystemFeature("android.software.leanback")
        val x86 = Build.SUPPORTED_ABIS.any { it.startsWith("x86") }
        return when {
            pm.hasSystemFeature("org.chromium.arc") -> "Chromebook (ChromeOS con Android)"
            x86 -> "Android en PC (procesador x86)"
            esTV -> "Android TV / Google TV (equipo de TV)"
            else -> "Android (teléfono, tablet o TV box genérico)"
        }
    }

    private fun chip(): String {
        var s = Build.HARDWARE
        if (Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL.isNotBlank() && Build.SOC_MODEL != "unknown") {
            s += " / " + Build.SOC_MODEL
        }
        return s
    }

    private fun cpuMaxMhz(): String = try {
        val khz = File("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq").readText().trim().toLong()
        "${khz / 1000} MHz"
    } catch (e: Exception) {
        "no disponible"
    }

    private fun infoDispositivo() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val m = ActivityManager.MemoryInfo()
        am.getMemoryInfo(m)
        val ramTotal = m.totalMem / 1048576
        val ramLibre = m.availMem / 1048576

        val st = StatFs(Environment.getDataDirectory().path)
        val total = st.totalBytes
        val libre = st.availableBytes
        val pctLibre = if (total > 0) libre * 100 / total else 0

        val root = esRoot()
        val permiso = checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED
        val versionApp = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "?" }

        val homeInfo = packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY
        )
        val inicio = when (val p = homeInfo?.activityInfo?.packageName) {
            null -> "desconocida"
            packageName -> "TV Limpio"
            "android" -> "sin definir (el sistema te pregunta)"
            else -> p
        }

        val avisos = ArrayList<String>()
        if (ramTotal < 768) avisos.add("RAM muy justa: irá lenta")
        else if (ramTotal < 1500) avisos.add("RAM justa (cerca de 1 GB): funciona, pero sin margen")
        if (libre < 1073741824L) avisos.add("Menos de 1 GB libre: libera espacio")
        else if (libre < 2147483648L) avisos.add("Poco espacio libre: conviene liberar")
        if (!root) avisos.add("Sin root: Desactivar apps y Limpiar caché no funcionarán")

        val veredicto = if (avisos.isEmpty()) "COMPATIBLE: funcionará bien"
        else "COMPATIBLE, con limitaciones:\n" + avisos.joinToString("\n") { "• $it" }

        val texto = """
RESULTADO
$veredicto

SISTEMA
Tipo: ${tipoSistema()}
Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
Parche de seguridad: ${Build.VERSION.SECURITY_PATCH}
Marca y modelo: ${Build.MANUFACTURER} ${Build.MODEL}
Root: ${if (root) "Sí" else "No detectado"}

PROCESADOR
Chip: ${chip()}
Arquitectura: ${Build.SUPPORTED_ABIS.joinToString(", ")}
Núcleos: ${Runtime.getRuntime().availableProcessors()}
Velocidad máxima: ${cpuMaxMhz()}

MEMORIA Y ALMACENAMIENTO
RAM: $ramTotal MB en total, $ramLibre MB libres
Almacenamiento: ${aGb(total)} en total, ${aGb(libre)} libres ($pctLibre %)

TV LIMPIO
Versión: $versionApp (requiere Android 6.0 o superior)
Permiso de animaciones: ${if (permiso) "Dado" else "Falta (paso de ADB)"}
Pantalla de inicio actual: $inicio

TV Limpio solo funciona en Android. No existe versión para Samsung (Tizen), LG (webOS), Roku, Apple TV ni Windows.
""".trimIndent()

        val tv = TextView(this).apply {
            text = texto
            textSize = 16f
            setPadding(dp(24), dp(16), dp(24), dp(8))
        }
        val sv = ScrollView(this).apply {
            addView(tv)
            isFocusable = true
            isFocusableInTouchMode = true
        }
        AlertDialog.Builder(this)
            .setTitle("Información del dispositivo")
            .setView(sv)
            .setPositiveButton("Cerrar", null)
            .show()
    }

    // ---------- Tema ----------

    private fun acento(): String = prefs().getString("acento", "#3D8BFF")!!

    private fun aplicarTema() {
        val color = Color.parseColor(prefs().getString("fondoColor", "#0F1419")!!)
        val f = File(filesDir, "fondo.jpg")
        if (prefs().getBoolean("img", false) && f.exists()) {
            val bmp = BitmapFactory.decodeFile(f.path)
            if (bmp != null) {
                // Capa oscura encima para que el texto se lea bien
                raiz.background = LayerDrawable(
                    arrayOf(BitmapDrawable(resources, bmp), ColorDrawable(Color.parseColor("#99000000")))
                )
                return
            }
        }
        raiz.background = ColorDrawable(color)
    }

    private fun tema() {
        val op = arrayOf("Color de acento", "Color de fondo", "Imagen de fondo", "Quitar imagen de fondo")
        AlertDialog.Builder(this)
            .setTitle("Tema")
            .setItems(op) { _, i ->
                when (i) {
                    0 -> elegirColor(
                        "Color de acento", "acento",
                        listOf("Azul" to "#3D8BFF", "Verde" to "#2ECC71", "Morado" to "#9B59B6",
                            "Naranja" to "#FF8C42", "Rojo" to "#E74C3C")
                    )
                    1 -> elegirColor(
                        "Color de fondo", "fondoColor",
                        listOf("Oscuro" to "#0F1419", "Negro" to "#000000", "Azul noche" to "#0B1D3A",
                            "Verde oscuro" to "#0E2A20", "Morado oscuro" to "#22123A")
                    )
                    2 -> elegirImagen()
                    3 -> { prefs().edit().putBoolean("img", false).apply(); aplicarTema() }
                }
            }
            .show()
    }

    private fun elegirColor(titulo: String, clave: String, op: List<Pair<String, String>>) {
        AlertDialog.Builder(this)
            .setTitle(titulo)
            .setItems(op.map { it.first }.toTypedArray()) { _, i ->
                prefs().edit().putString(clave, op[i].second).apply()
                aplicarTema()
                cargarApps()
            }
            .show()
    }

    private fun elegirImagen() {
        try {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "image/*"
            }, 77)
        } catch (e: Exception) {
            try {
                startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }, 77)
            } catch (e2: Exception) {
                toast("Tu TV box no tiene selector de archivos. Instala un explorador de archivos.")
            }
        }
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        val uri = data?.data
        if (req != 77 || res != RESULT_OK || uri == null) return
        try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            var s = 1
            while (o.outWidth / s > 1280) s *= 2   // reducir: el TV box solo tiene 1 GB de RAM
            val o2 = BitmapFactory.Options().apply {
                inSampleSize = s
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) }
            if (bmp == null) { toast("No se pudo cargar la imagen"); return }
            FileOutputStream(File(filesDir, "fondo.jpg")).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            prefs().edit().putBoolean("img", true).apply()
            aplicarTema()
        } catch (e: Exception) {
            toast("No se pudo cargar la imagen")
        }
    }

    // ---------- Funciones con ROOT ----------

    private fun root(cmd: String): Boolean = try {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
        p.waitFor() == 0
    } catch (e: Exception) {
        false
    }

    private fun desactivarApps() {
        val pm = packageManager
        val protegidos = listOf(
            "com.android.settings", "com.android.systemui", "com.google.android.gms",
            "com.google.android.gsf", "com.android.vending", "packageinstaller",
            "inputmethod", "com.android.providers", "com.android.shell"
        )
        val apps = ArrayList<Pair<String, String>>()
        val vistos = HashSet<String>()
        for (cat in listOf(Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER)) {
            val i = Intent(Intent.ACTION_MAIN).addCategory(cat)
            for (r in pm.queryIntentActivities(i, 0)) {
                val p = r.activityInfo.packageName
                if (p == packageName || protegidos.any { p.contains(it) } || !vistos.add(p)) continue
                apps.add(Pair(p, r.loadLabel(pm).toString()))
            }
        }
        apps.sortBy { it.second.lowercase() }
        val marcadas = BooleanArray(apps.size)
        AlertDialog.Builder(this)
            .setTitle("Elige las apps a desactivar")
            .setMultiChoiceItems(apps.map { it.second }.toTypedArray(), marcadas) { _, i, c -> marcadas[i] = c }
            .setPositiveButton("Desactivar") { _, _ ->
                val elegidas = apps.filterIndexed { i, _ -> marcadas[i] }.map { it.first }
                if (elegidas.isEmpty()) return@setPositiveButton
                Thread {
                    val hechas = elegidas.filter { root("pm disable-user --user 0 $it") }
                    val s = HashSet(prefs().getStringSet("desactivadas", emptySet())!!)
                    s.addAll(hechas)
                    prefs().edit().putStringSet("desactivadas", s).apply()
                    runOnUiThread {
                        toast(
                            if (hechas.isEmpty()) "No se pudo. ¿Diste permiso de root a TV Limpio?"
                            else "Desactivadas: ${hechas.size} de ${elegidas.size}"
                        )
                        cargarApps()
                    }
                }.start()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun reactivarApps() {
        val lista = ArrayList(prefs().getStringSet("desactivadas", emptySet())!!)
        if (lista.isEmpty()) { toast("No hay apps desactivadas por TV Limpio"); return }
        lista.sort()
        val marcadas = BooleanArray(lista.size)
        AlertDialog.Builder(this)
            .setTitle("Elige las apps a reactivar")
            .setMultiChoiceItems(lista.toTypedArray(), marcadas) { _, i, c -> marcadas[i] = c }
            .setPositiveButton("Reactivar") { _, _ ->
                val elegidas = lista.filterIndexed { i, _ -> marcadas[i] }
                if (elegidas.isEmpty()) return@setPositiveButton
                Thread {
                    val hechas = elegidas.filter { root("pm enable $it") }
                    val s = HashSet(prefs().getStringSet("desactivadas", emptySet())!!)
                    s.removeAll(hechas.toSet())
                    prefs().edit().putStringSet("desactivadas", s).apply()
                    runOnUiThread {
                        toast("Reactivadas: ${hechas.size} de ${elegidas.size}")
                        cargarApps()
                    }
                }.start()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun limpiarCache() {
        Thread {
            val ok = root("pm trim-caches 999G")
            runOnUiThread {
                actualizarInfo()
                toast(if (ok) "Caché limpiada" else "No se pudo. ¿Diste permiso de root a TV Limpio?")
            }
        }.start()
    }

    private fun abrir(vararg acciones: String) {
        for (a in acciones) {
            try { startActivity(Intent(a)); return } catch (e: Exception) { }
        }
        toast("Tu TV box no tiene esa pantalla")
    }
}
