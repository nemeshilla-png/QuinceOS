package app.quinceos

import org.json.JSONObject

data class Slot(val id: String, val label: String, val required: Boolean, val kind: String, val template: String)
data class Profile(
    val id: String, val name: String, val arch: String, val iosRange: String, val machine: String,
    val qemuBinary: String, val note: String, val baseArgs: List<String>, val slots: List<Slot>
)

fun parseProfiles(json: String): List<Profile> {
    val arr = JSONObject(json).getJSONArray("profiles")
    return (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val sl = o.getJSONArray("slots")
        val ba = o.getJSONArray("baseArgs")
        Profile(
            o.getString("id"), o.getString("name"), o.getString("arch"), o.getString("iosRange"),
            o.getString("machine"), o.getString("qemuBinary"), o.optString("note"),
            (0 until ba.length()).map { ba.getString(it) },
            (0 until sl.length()).map { j ->
                val s = sl.getJSONObject(j)
                Slot(s.getString("id"), s.getString("label"), s.getBoolean("required"), s.getString("kind"), s.getString("template"))
            }
        )
    }
}

fun missingRequired(p: Profile, files: Map<String, String>) =
    p.slots.filter { it.required && files[it.id] == null }

/** Builds the QEMU argv from whichever boot files the user inserted. No GPU: display is VNC. */
fun buildArgs(p: Profile, files: Map<String, String>): List<String> {
    val machineOpts = mutableListOf(p.machine)
    val args = mutableListOf<String>()
    for (s in p.slots) {
        val path = files[s.id] ?: continue
        val t = s.template.replace("{path}", path)
        if (s.kind == "machineOpt") machineOpts += t else args += t.split(" ", limit = 2)
    }
    return listOf("-M", machineOpts.joinToString(",")) + p.baseArgs + args +
        listOf("-display", "none", "-vnc", "127.0.0.1:0")
}
