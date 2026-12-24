package com.voxguard

sealed interface Cmd {
  data class Open(val app: String) : Cmd
  object Lock : Cmd; object Time : Cmd; object Battery : Cmd; object Torch : Cmd; object Stop : Cmd; object Unknown : Cmd
}

/** Returns null when the wake phrase is absent. */
fun parse(heard: String): Cmd? {
  val s = heard.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex(" +"), " ").trim()
  val wake = Regex("^(hey|hay|hi) (vox|box|fox|vocs|voks)\\b").find(s) ?: return null
  val c = s.substring(wake.range.last + 1).trim().removePrefix("can you ").removeSuffix(" please")
  Regex("^(open|launch|start) (.+)").find(c)?.let { return Cmd.Open(it.groupValues[2]) }
  return when (c) {
    "lock my phone", "lock the phone", "lock phone" -> Cmd.Lock
    "what time is it", "what s the time" -> Cmd.Time
    "what is my battery percentage", "battery level" -> Cmd.Battery
    "turn on flashlight", "turn on the flashlight" -> Cmd.Torch
    "stop listening" -> Cmd.Stop
    else -> Cmd.Unknown
  }
}

/** Exact name first, then partial. More than one result means ambiguous. */
fun <T> matchApps(query: String, apps: List<Pair<String, T>>): List<Pair<String, T>> {
  fun n(x: String) = x.lowercase().filter { it.isLetterOrDigit() }
  val q = n(query)
  if (q.isEmpty()) return emptyList()
  return apps.filter { n(it.first) == q }.ifEmpty { apps.filter { q in n(it.first) } }
}
