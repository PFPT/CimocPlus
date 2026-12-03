package com.haleydu.cimoc.source

import com.haleydu.cimoc.data.PreferenceManager
import com.haleydu.cimoc.shared.model.SliderSample
import com.haleydu.cimoc.shared.model.SourceLoginPuzzle
import com.haleydu.cimoc.shared.model.SourceLoginStep
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

class BaiNiaoAuth(
    private val preferences: PreferenceManager,
    client: OkHttpClient? = null
) {
    private val http = client ?: OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun puzzle(): SourceLoginPuzzle {
        val root = get(BaiNiaoShe.ORIGIN + "/api/auth?action=captcha")
        val id = root.optString("captchaId")
        val background = image(root.optString("bgImg"))
        val piece = image(root.optString("pieceImg"))
        if (!root.optBoolean("success", false) || id.isEmpty() || background.isEmpty() || piece.isEmpty()) {
            throw IllegalStateException(root.optString("message").ifEmpty { "拼图加载失败" })
        }
        return SourceLoginPuzzle(id, background, piece)
    }

    fun login(
        email: String,
        password: String,
        captchaId: String,
        slideX: Int,
        trajectory: List<SliderSample>
    ): SourceLoginStep {
        val samples = JSONArray()
        val points = if (trajectory.isEmpty()) listOf(SliderSample(slideX, 0, 0)) else trajectory
        for (point in points) {
            samples.put(JSONObject().put("x", point.x).put("y", point.y).put("t", point.t))
        }
        val verified = post(
            JSONObject()
                .put("action", "verify-slider")
                .put("captchaId", captchaId)
                .put("slideX", slideX)
                .put("trajectory", samples)
        )
        val ticket = verified.optString("verifiedTicket")
        if (ticket.isEmpty()) {
            return SourceLoginStep.Rejected(
                verified.optString("message").ifEmpty { "拼图未对准，请重试" },
                true
            )
        }
        val account = email.trim()
        val body = JSONObject()
            .put("action", "login")
            .put("password", password)
            .put("captchaTicket", ticket)
            .put("deviceId", deviceId())
        if (account.contains("@")) {
            body.put("email", account)
        } else {
            body.put("account", account)
        }
        val signed = post(body)
        val token = signed.optString("token")
        if (!signed.optBoolean("success", false) || token.isEmpty()) {
            return SourceLoginStep.Rejected(
                signed.optString("message").ifEmpty { "登录失败" },
                false
            )
        }
        preferences.putString(PreferenceManager.PREF_BAINIAOSHE_TOKEN, token)
        return SourceLoginStep.SignedIn
    }

    private fun deviceId(): String {
        val existing = preferences.getString(PreferenceManager.PREF_BAINIAOSHE_DEVICE)
        if (!existing.isNullOrEmpty()) return existing
        val created = "dev_m_" + UUID.randomUUID()
        preferences.putString(PreferenceManager.PREF_BAINIAOSHE_DEVICE, created)
        return created
    }

    private fun get(url: String): JSONObject {
        val request = Request.Builder().url(url).headers(headers()).get().build()
        return execute(request)
    }

    private fun post(body: JSONObject): JSONObject {
        val request = Request.Builder()
            .url(BaiNiaoShe.ORIGIN + "/api/auth")
            .headers(headers())
            .post(body.toString().toRequestBody(JSON))
            .build()
        return execute(request)
    }

    private fun execute(request: Request): JSONObject {
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (text.isEmpty()) return JSONObject()
            return JSONObject(text)
        }
    }

    private fun headers() = okhttp3.Headers.Builder()
        .add("User-Agent", BaiNiaoShe.USER_AGENT)
        .add("Accept", "application/json")
        .add("X-JMS-Client", "touch")
        .add("Referer", BaiNiaoShe.ORIGIN + "/")
        .build()

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()

        private fun image(value: String): String {
            if (value.isEmpty()) return ""
            if (value.startsWith("http://") || value.startsWith("https://") || value.startsWith("data:")) {
                return value
            }
            return "data:image/png;base64,$value"
        }
    }
}
