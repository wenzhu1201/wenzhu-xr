package com.wenzhu.lanagent

import android.content.Context

/** 头显上只要记住三样：大脑 IP、端口、token。 */
object Prefs {
    private const val FILE = "lanagent"

    fun ip(ctx: Context): String = get(ctx, "ip", "192.168.31.160")
    fun port(ctx: Context): Int = get(ctx, "port", "8770").toIntOrNull() ?: 8770
    fun token(ctx: Context): String = get(ctx, "token", "wenzhu-lan-8770")

    /** 用户（或自动发现）填过地址没有。没填过就先自己找电脑。 */
    fun hasIp(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("ip", null).isNullOrBlank().not()

    fun save(ctx: Context, ip: String, port: String, token: String) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("ip", ip.trim())
            .putString("port", port.trim())
            .putString("token", token.trim())
            .apply()
    }

    fun get(ctx: Context, key: String, def: String): String =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(key, def) ?: def
}
