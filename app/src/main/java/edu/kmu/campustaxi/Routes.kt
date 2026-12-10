package edu.kmu.campustaxi

import kotlinx.coroutines.delay
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import kotlin.math.ceil

// Keep DEMO true for the required classroom run. Live mode is an extension.
object MapConfig {
    const val DEMO = true
    const val ROUTER = "https://router.project-osrm.org/"
    const val TILE = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
}

data class Geometry(val type: String?, val coordinates: List<List<Double>>?)
data class Road(val distance: Double?, val duration: Double?, val geometry: Geometry?)
data class RoadResponse(val code: String?, val routes: List<Road>?)

interface RouteApi {
    @GET("route/v1/driving/{points}?overview=full&geometries=geojson")
    suspend fun route(@Path("points") points: String): RoadResponse
}

class Routes {
    private val api = Retrofit.Builder()
        .baseUrl(MapConfig.ROUTER)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(RouteApi::class.java)

    suspend fun preview(from: Place, to: Place): Preview? {
        if (from.id == to.id) return null
        if (MapConfig.DEMO) {
            delay(600)
            if (setOf(from.id, to.id) != setOf("campus", "station")) return null
            return Preview(1250, 240, listOf(from, to), "DEMO: schematic line, not road directions")
        }
        val result = api.route("${from.lon},${from.lat};${to.lon},${to.lat}")
        if (result.code == "NoRoute") return null
        require(result.code == "Ok")
        val road = result.routes?.firstOrNull() ?: return null
        val distance = requireNotNull(road.distance)
        val duration = requireNotNull(road.duration)
        require(distance.isFinite() && ceil(distance) in 1.0..100000.0)
        require(duration.isFinite() && duration in 0.0..604800.0)
        require(road.geometry?.type == "LineString")
        val points = requireNotNull(road.geometry?.coordinates).mapIndexed { i, pair ->
            require(pair.size >= 2 && pair[0].isFinite() && pair[1].isFinite())
            require(pair[0] in -180.0..180.0 && pair[1] in -90.0..90.0)
            Place(i.toString(), "Route point", pair[1], pair[0])
        }
        require(points.size >= 2)
        return Preview(ceil(distance).toInt(), ceil(duration).toInt(), points, "OSRM road estimate")
    }
}