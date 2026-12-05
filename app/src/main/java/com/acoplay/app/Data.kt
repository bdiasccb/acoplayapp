package com.acoplay.app

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/* ===== Configuração: troque aqui se mudar o endereço do painel ===== */
object Config {
    // TESTE: painel de teste. Para usar o painel de verdade, troque newacoplay por newibo.
    const val PANEL = "https://acoplay.com/newacoplay/api/"
    // Nome que o app usa para se apresentar ao servidor (alguns servidores bloqueiam nomes desconhecidos)
    const val UA = "IPTVSmartersPlayer"
    // Link do QR Code da tela de entrada. O MAC do aparelho vai no final.
    const val QR_URL = "https://acoplay.com/newacoplay/api/pagamento.php?mac="
}

data class Account(val host: String, val user: String, val pass: String, val name: String, val expire: String)
data class Category(val id: String, val name: String)
enum class Kind { LIVE, MOVIE, SERIES }
data class Item(
    val id: String, val name: String, val image: String, val kind: Kind,
    val ext: String = "ts", val num: Int = 0, val cat: String = ""
)
data class Episode(val id: String, val title: String, val ext: String, val image: String)

object Net {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    fun get(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", Config.UA).build()
        return http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw Exception("Erro ${r.code}")
            r.body?.string() ?: ""
        }
    }

    fun postJson(url: String, json: String): String {
        val body = json.toRequestBody("application/json".toMediaType())
        val req = Request.Builder().url(url).post(body).header("User-Agent", Config.UA).build()
        return http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw Exception("Erro ${r.code}")
            r.body?.string() ?: ""
        }
    }
}

private fun b64(s: String) = Base64.encodeToString(s.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

object Panel {
    @SuppressLint("HardwareIds")
    fun deviceId(ctx: Context): String =
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: "0"

    fun mac(ctx: Context): String {
        var m = deviceId(ctx).filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }
        m = if (m.length < 12) m.padEnd(12, '0') else m.substring(0, 12)
        return m.uppercase().chunked(2).joinToString(":")
    }

    fun logoUrl(ctx: Context) = Config.PANEL + "logo_r.php?mac=" + deviceId(ctx)
    fun bgUrl(ctx: Context) = Config.PANEL + "bg_r.php?mac=" + deviceId(ctx)
    fun qrText(ctx: Context) = Config.QR_URL + mac(ctx)

    /** Só pergunta se o aparelho já tem lista (não cria teste). null = não deu para saber. */
    fun hasList(ctx: Context): Boolean? = try {
        JSONObject(Net.get(Config.PANEL + "status_r.php?mac=" + deviceId(ctx))).getBoolean("lista")
    } catch (e: Exception) {
        null
    }

    /** Pergunta ao painel qual lista este aparelho tem (no modo teste, o ChatBot gera o teste). */
    fun loadAccount(ctx: Context): Account? {
        val inner = JSONObject()
            .put("app_device_id", b64(deviceId(ctx)))
            .put("app_type", "android")
            .put("version", "4.0")
            .put("is_paid", false)
        val body = JSONObject().put("data", b64(inner.toString()) + "aa").toString()
        val resp = Net.postJson(Config.PANEL + "getappuser.php", body)
        val data = JSONObject(resp).getString("data")
        val txt = String(Base64.decode(data.dropLast(2), Base64.DEFAULT), Charsets.UTF_8).trim()
        if (txt == "invalid" || !txt.startsWith("{")) return null
        val api = JSONObject(txt)
        val urls = api.optJSONArray("urls") ?: return null
        for (i in 0 until urls.length()) {
            val u = urls.optJSONObject(i) ?: continue
            val full = u.optString("url").trim()
            if (full.isBlank() || full == "null") continue
            // Se usuário/senha vierem vazios, tira do próprio link M3U (get.php?username=..&password=..)
            val q = android.net.Uri.parse(full.replace(" ", ""))
            val user = u.optString("username").trim().takeIf { it.isNotBlank() && it != "null" }
                ?: q.getQueryParameter("username")?.trim() ?: continue
            val pass = u.optString("password").trim().takeIf { it.isNotBlank() && it != "null" }
                ?: q.getQueryParameter("password")?.trim() ?: ""
            val host = full.substringBefore("/get.php").substringBefore("/player_api.php").trim().trimEnd('/')
            return Account(host, user, pass, u.optString("name"), api.optString("expire_date"))
        }
        return null
    }

    /** Entrar com usuário e senha. Devolve null se deu certo, ou a mensagem de erro. */
    fun login(ctx: Context, user: String, pass: String): String? {
        // Confere o login direto do aparelho (alguns servidores bloqueiam o painel)
        var dns = ""
        var exp = 0L
        runCatching {
            val l = JSONObject(Net.get(Config.PANEL + "login_r.php?lista=1")).optJSONArray("dns")
            if (l != null) for (i in 0 until l.length()) {
                val d = l.getString(i).trim().trimEnd('/')
                val t = runCatching {
                    JSONObject(Net.get("$d/player_api.php?username=${enc(user.trim())}&password=${enc(pass.trim())}"))
                }.getOrNull() ?: continue
                val ui = t.optJSONObject("user_info") ?: continue
                if (ui.optString("auth") == "1") {
                    dns = d
                    exp = ui.optString("exp_date").toLongOrNull() ?: 0L
                    break
                }
            }
        }
        val body = JSONObject()
            .put("mac", deviceId(ctx))
            .put("username", user.trim())
            .put("password", pass.trim())
            .put("dns", dns)
            .put("exp", exp)
            .toString()
        val r = JSONObject(Net.postJson(Config.PANEL + "login_r.php", body))
        return if (r.optBoolean("ok")) null else r.optString("erro", "Não foi possível entrar.")
    }

    fun banners(ctx: Context): List<String> = try {
        val a = JSONObject(Net.get(Config.PANEL + "banners_r.php?mac=" + deviceId(ctx))).optJSONArray("banners")
        if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }
    } catch (e: Exception) {
        emptyList()
    }
}

class Xtream(private val a: Account) {
    private fun api(action: String, extra: String = ""): String =
        Net.get("${a.host}/player_api.php?username=${enc(a.user)}&password=${enc(a.pass)}&action=$action$extra")

    fun categories(kind: Kind): List<Category> {
        val action = when (kind) {
            Kind.LIVE -> "get_live_categories"
            Kind.MOVIE -> "get_vod_categories"
            Kind.SERIES -> "get_series_categories"
        }
        val arr = JSONArray(api(action))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Category(o.optString("category_id"), o.optString("category_name"))
        }
    }

    private fun liveItem(o: JSONObject) = Item(
        o.optString("stream_id"), o.optString("name"), o.optString("stream_icon"), Kind.LIVE,
        "ts", o.optInt("num"), o.optString("category_id")
    )

    fun items(kind: Kind, categoryId: String): List<Item> {
        val action = when (kind) {
            Kind.LIVE -> "get_live_streams"
            Kind.MOVIE -> "get_vod_streams"
            Kind.SERIES -> "get_series"
        }
        val arr = JSONArray(api(action, "&category_id=" + enc(categoryId)))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            when (kind) {
                Kind.LIVE -> liveItem(o)
                Kind.MOVIE -> Item(o.optString("stream_id"), o.optString("name"), o.optString("stream_icon"), kind,
                    o.optString("container_extension").ifBlank { "mp4" }, 0, o.optString("category_id"))
                Kind.SERIES -> Item(o.optString("series_id"), o.optString("name"), o.optString("cover"), kind,
                    "ts", 0, o.optString("category_id"))
            }
        }
    }

    /** Todos os canais ao vivo (para a lista da tela inicial). */
    fun allLive(): List<Item> {
        val arr = JSONArray(api("get_live_streams"))
        return (0 until arr.length()).map { liveItem(arr.getJSONObject(it)) }
    }

    /** Programa atual do canal, ex.: "20:00 - 21:00  Jornal". null se o servidor não tiver guia. */
    fun shortEpg(streamId: String): String? {
        val o = JSONObject(api("get_short_epg", "&stream_id=" + enc(streamId) + "&limit=1"))
        val a = o.optJSONArray("epg_listings") ?: return null
        if (a.length() == 0) return null
        val e = a.getJSONObject(0)
        val raw = e.optString("title")
        val title = runCatching { String(Base64.decode(raw, Base64.DEFAULT), Charsets.UTF_8) }.getOrDefault(raw)
        val ini = e.optString("start").let { if (it.length >= 16) it.substring(11, 16) else "" }
        val fim = e.optString("end").let { if (it.length >= 16) it.substring(11, 16) else "" }
        return if (ini.isNotEmpty()) "$ini - $fim  $title" else title
    }

    fun episodes(seriesId: String): Map<String, List<Episode>> {
        val o = JSONObject(api("get_series_info", "&series_id=" + enc(seriesId)))
        val eps = o.optJSONObject("episodes") ?: return emptyMap()
        val out = linkedMapOf<String, List<Episode>>()
        for (season in eps.keys()) {
            val arr = eps.optJSONArray(season) ?: continue
            out[season] = (0 until arr.length()).map {
                val e = arr.getJSONObject(it)
                Episode(
                    e.optString("id"),
                    e.optString("title"),
                    e.optString("container_extension").ifBlank { "mp4" },
                    e.optJSONObject("info")?.optString("movie_image") ?: ""
                )
            }
        }
        return out
    }

    fun streamUrl(item: Item): String = when (item.kind) {
        Kind.LIVE -> "${a.host}/live/${a.user}/${a.pass}/${item.id}.ts"
        Kind.MOVIE -> "${a.host}/movie/${a.user}/${a.pass}/${item.id}.${item.ext}"
        Kind.SERIES -> ""
    }

    fun episodeUrl(e: Episode) = "${a.host}/series/${a.user}/${a.pass}/${e.id}.${e.ext}"
}

object History {
    data class Entry(val name: String, val image: String, val url: String, val pos: Long, val dur: Long) {
        val progress: Float get() = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    }

    private fun prefs(c: Context) = c.getSharedPreferences("aco", Context.MODE_PRIVATE)

    fun load(c: Context): List<Entry> = try {
        val a = JSONArray(prefs(c).getString("hist", "[]"))
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Entry(o.optString("n"), o.optString("i"), o.optString("u"), o.optLong("p"), o.optLong("d"))
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun save(c: Context, list: List<Entry>) {
        val a = JSONArray()
        list.take(15).forEach {
            a.put(JSONObject().put("n", it.name).put("i", it.image).put("u", it.url).put("p", it.pos).put("d", it.dur))
        }
        prefs(c).edit().putString("hist", a.toString()).apply()
    }

    fun add(c: Context, name: String, image: String, url: String) {
        val old = load(c)
        val prev = old.firstOrNull { it.url == url }
        save(c, listOf(prev?.copy(name = name, image = image) ?: Entry(name, image, url, 0, 0)) + old.filter { it.url != url })
    }

    fun savePos(c: Context, url: String, pos: Long, dur: Long) {
        if (dur <= 0) return
        save(c, load(c).map { if (it.url == url) it.copy(pos = pos, dur = dur) else it })
    }

    fun position(c: Context, url: String): Long {
        val e = load(c).firstOrNull { it.url == url } ?: return 0
        return if (e.dur > 0 && e.pos < e.dur * 0.95) e.pos else 0
    }
}
