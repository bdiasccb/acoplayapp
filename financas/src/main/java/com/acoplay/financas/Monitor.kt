package com.acoplay.financas

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Cor de realce verde da notificação. */
private const val VERDE = 0xFF22C55E.toInt()

/** Guarda o endereço e a chave do servidor. */
object Conf {
    private fun p(c: Context) = c.getSharedPreferences("fin", Context.MODE_PRIVATE)
    fun url(c: Context) = p(c).getString("url", "") ?: ""
    fun chave(c: Context) = p(c).getString("chave", "") ?: ""
    fun ultimo(c: Context) = p(c).getLong("ultimo", -1)
    fun salvar(c: Context, url: String, chave: String) = p(c).edit().putString("url", url.trimEnd('/')).putString("chave", chave.trim()).putLong("ultimo", -1).apply()
    fun setUltimo(c: Context, v: Long) = p(c).edit().putLong("ultimo", v).apply()
    fun pronto(c: Context) = url(c).isNotBlank() && chave(c).isNotBlank()
}

object Rede {
    fun get(c: Context, extra: String = ""): JSONObject {
        val u = URL(Conf.url(c) + "/api.php?k=" + URLEncoder.encode(Conf.chave(c), "UTF-8") + extra)
        val con = u.openConnection() as HttpURLConnection
        con.connectTimeout = 15000; con.readTimeout = 30000
        try { return JSONObject(con.inputStream.bufferedReader().readText()) } finally { con.disconnect() }
    }
}

/** Som de caixa registradora (gerado aqui mesmo, sem arquivo). */
object Som {
    fun dinheiro() {
        val taxa = 44100
        val dur = (taxa * 1.1).toInt()
        val buf = ShortArray(dur)
        fun sino(ini: Double, freq: Double, vol: Double) {
            val s0 = (ini * taxa).toInt()
            for (i in s0 until dur) {
                val t = (i - s0).toDouble() / taxa
                val env = exp(-t * 6.0)
                val v = vol * env * (sin(2 * PI * freq * t) + 0.5 * sin(2 * PI * freq * 2.76 * t) + 0.25 * sin(2 * PI * freq * 5.4 * t))
                buf[i] = (buf[i] + v * 9000).coerceIn(-32000.0, 32000.0).toInt().toShort()
            }
        }
        // "plim" da gaveta + moedas
        for (k in 0 until 6) { val t0 = k * 0.025; for (i in (t0 * taxa).toInt() until ((t0 + 0.02) * taxa).toInt()) buf[i] = (buf[i] + ((Math.random() - 0.5) * 9000 * (1 - k / 6.0))).toInt().toShort() }
        sino(0.12, 1318.5, 1.0); sino(0.30, 1760.0, 1.1); sino(0.33, 2637.0, 0.5)
        val at = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(taxa).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(buf.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
        at.write(buf, 0, buf.size); at.play()
        Thread.sleep(1200); at.release()
    }
}

/** Fica rodando e confere o servidor a cada 20 segundos. */
class Monitor : Service(), TextToSpeech.OnInitListener {
    @Volatile private var rodando = false
    private var tts: TextToSpeech? = null
    private var ttsOk = false

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        canais(this)
        val abrir = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "monitor").setSmallIcon(R.drawable.ic_notif).setColor(VERDE).setContentTitle("AcoFinanças ativo")
            .setContentText("Avisando pagamentos em tempo real").setContentIntent(abrir).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(1, n)
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        ttsOk = status == TextToSpeech.SUCCESS
        tts?.language = Locale("pt", "BR")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!rodando) { rodando = true; thread { laco() } }
        return START_STICKY
    }

    private fun laco() {
        while (rodando) {
            try {
                if (Conf.pronto(this)) {
                    val desde = Conf.ultimo(this)
                    val j = Rede.get(this, "&so_eventos=1&desde=" + maxOf(0, desde))
                    val ult = j.optLong("ultimo")
                    if (desde < 0) Conf.setUltimo(this, ult) // primeira vez: não avisa coisas antigas
                    else {
                        val evs = j.optJSONArray("eventos")
                        for (i in 0 until (evs?.length() ?: 0)) {
                            val e = evs!!.getJSONObject(i)
                            avisar(e)
                            Conf.setUltimo(this, e.optLong("id"))
                        }
                    }
                }
            } catch (_: Exception) {}
            Thread.sleep(20000)
        }
    }

    private fun avisar(e: JSONObject) {
        val tipo = e.optString("tipo")
        val som = tipo == "pagamento"
        val fala = e.optString("falar")
        val canal = if (tipo == "vence_hoje") "vencimentos" else "pagamentos"
        val nm = getSystemService(NotificationManager::class.java)
        val abrir = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, canal).setSmallIcon(R.drawable.ic_notif).setColor(VERDE)
            .setContentTitle(e.optString("titulo")).setContentText(e.optString("texto"))
            .setStyle(Notification.BigTextStyle().bigText(e.optString("texto"))).setContentIntent(abrir).setAutoCancel(true).build()
        nm.notify(e.optInt("id") + 10, n)
        if (som) { try { Som.dinheiro(); Thread.sleep(2000) } catch (_: Exception) {} }
        if (ttsOk && fala.isNotBlank()) tts?.speak(fala, TextToSpeech.QUEUE_ADD, null, "p" + e.optInt("id"))
    }

    override fun onDestroy() { rodando = false; tts?.shutdown(); super.onDestroy() }

    companion object {
        fun canais(c: Context) {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("monitor", "Serviço ativo", NotificationManager.IMPORTANCE_MIN))
            nm.createNotificationChannel(NotificationChannel("pagamentos", "Pagamentos", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
            nm.createNotificationChannel(NotificationChannel("vencimentos", "Vencem hoje", NotificationManager.IMPORTANCE_HIGH))
        }
        fun iniciar(c: Context) {
            if (!Conf.pronto(c)) return
            val i = Intent(c, Monitor::class.java)
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
        }
    }
}

class AoLigar : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_BOOT_COMPLETED) Monitor.iniciar(c) }
}
