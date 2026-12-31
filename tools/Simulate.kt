import com.blockshoot.core.*

/** Headless check: bots play every mode on every map. */
fun main() {
    var failed = false
    for (mapName in Maps.names) for (mode in Mode.values()) {
        val match = Match(MatchConfig(mode = mode, map = mapName, difficulty = 2, seed = 7))
        for (site in match.map.sites) for (from in listOf(match.map.attackSpawn, match.map.defendSpawn)) {
            val path = match.nav.path(from, Vec3(site.x, 0f, site.z))
            if (path.isEmpty() || path.last().flatDistance(Vec3(site.x, 0f, site.z)) > 2f) {
                println("NO PATH on $mapName to ${site.name}"); failed = true
            }
        }
        var t = 0f
        var plants = 0
        var planted = false
        while (match.phase != Phase.MATCH_END && t < 2400f) {
            match.update(1f / 30f)
            match.sounds.clear()
            if (match.bombPlanted && !planted) plants++
            planted = match.bombPlanted
            t += 1f / 30f
        }
        println("$mapName $mode: ${match.phase} score ${match.score(Team.ATTACK)}:${match.score(Team.DEFEND)} " +
            "kills ${match.actors.sumOf { it.kills }} rounds ${match.round} plants $plants time ${t.toInt()}s")
        if (match.phase != Phase.MATCH_END) failed = true
    }
    if (failed) kotlin.system.exitProcess(1)
}
