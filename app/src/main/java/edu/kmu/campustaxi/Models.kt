package edu.kmu.campustaxi

data class Place(val id: String, val label: String, val lat: Double, val lon: Double)

object Catalog {
    // Approximate classroom markers, not verified taxi stands.
    val places = listOf(
        Place("campus", "Keimyung campus demo point", 35.8536, 128.4800),
        Place("station", "Keimyung University Station demo point", 35.8518, 128.4780)
    )
}

data class Ride(val id: String, val label: String, val base: Long)

val rides = listOf(Ride("standard", "Standard", 4000), Ride("large", "Large", 6000))

data class Draft(
    val pickup: Int = 0,
    val destination: Int = 1,
    val ride: Int = 0,
    val passengers: Int = 1
)

data class Preview(
    val metres: Int,
    val seconds: Int,
    val points: List<Place>,
    val source: String
)

data class Request(
    val pickup: String = "",
    val destination: String = "",
    val rideId: String = "",
    val passengers: Int = 1,
    val pickupLat: Double = 0.0,
    val pickupLon: Double = 0.0,
    val destinationLat: Double = 0.0,
    val destinationLon: Double = 0.0
)

data class Trip(
    val status: String = "SEARCHING",
    val fareWon: Long = 0,
    val driver: String = "",
    val updatedAt: Long = 0,
    val note: String = ""
)

val terminalStatuses = setOf("COMPLETED", "CANCELLED", "NO_DRIVERS")
val statuses = setOf("SEARCHING", "ASSIGNED", "ARRIVING", "IN_PROGRESS") + terminalStatuses

fun fare(base: Long, metres: Int): Long {
    require(metres in 1..100000)
    require(base in 0..1000000)
    return base + ((metres + 999) / 1000) * 700L
}

fun canCancel(status: String): Boolean =
    status in setOf("SEARCHING", "ASSIGNED", "ARRIVING")

fun canMove(from: String, to: String): Boolean = when (from) {
    "SEARCHING" -> to in setOf("ASSIGNED", "CANCELLED", "NO_DRIVERS")
    "ASSIGNED" -> to in setOf("ARRIVING", "CANCELLED")
    "ARRIVING" -> to in setOf("IN_PROGRESS", "CANCELLED")
    "IN_PROGRESS" -> to == "COMPLETED"
    else -> false
}
