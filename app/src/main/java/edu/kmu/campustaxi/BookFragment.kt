package edu.kmu.campustaxi

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.bottomsheet.BottomSheetDialog
import edu.kmu.campustaxi.databinding.FragmentBookBinding
import edu.kmu.campustaxi.databinding.SheetRideBinding
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.util.Locale

class BookFragment : Fragment(R.layout.fragment_book) {
    private val model: BookingModel by viewModels()
    private var binding: FragmentBookBinding? = null
    private var syncingSpinners = false
    private var sheet: BottomSheetDialog? = null

    private var largeTextEnabled = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Configuration.getInstance().userAgentValue = requireContext().packageName
        val b = FragmentBookBinding.bind(view)
        binding = b

        b.map.setMultiTouchControls(true)
        b.map.setTileSource(
            XYTileSource(
                "Mapnik", 1, 19, 256, ".png",
                arrayOf(MapConfig.TILE.replace("{z}/{x}/{y}.png", ""))
            )
        )

        val placeLabels = Catalog.places.map { it.label }
        b.pickup.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, placeLabels)
        b.destination.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, placeLabels)

        val placeListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (syncingSpinners) return
                val current = model.state.value.draft
                val next = if (parent?.id == R.id.pickup) current.copy(pickup = pos) else current.copy(destination = pos)
                if (next != current) model.change(next)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        b.pickup.onItemSelectedListener = placeListener
        b.destination.onItemSelectedListener = placeListener

        b.chooseRide.setOnClickListener { openRideSheet() }
        b.preview.setOnClickListener { model.preview() }
        b.book.setOnClickListener { model.book() }
        b.cancel.setOnClickListener { model.cancel() }
        b.newBooking.setOnClickListener { model.newBooking() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    model.state.collect { s -> render(b, s) }
                }
                launch {
                    model.largeText.collect { enabled ->
                        largeTextEnabled = enabled
                        applyLargeText(b, enabled)
                    }
                }
            }
        }
    }

    private fun openRideSheet() {
        val current = model.state.value.draft
        val dialog = BottomSheetDialog(requireContext())
        val sb = SheetRideBinding.inflate(layoutInflater)
        dialog.setContentView(sb.root)
        sb.root.systemPadding()

        if (current.ride == 1) sb.rideLarge.isChecked = true else sb.rideStandard.isChecked = true
        val counts = (1..4).map { if (it == 1) "1 passenger" else "$it passengers" }
        sb.passengers.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, counts)
        sb.passengers.setSelection((current.passengers - 1).coerceIn(0, 3))

        sb.applyRide.setOnClickListener {
            val rideIdx = if (sb.rideLarge.isChecked) 1 else 0
            val pax = sb.passengers.selectedItemPosition + 1
            model.change(current.copy(ride = rideIdx, passengers = pax))
            dialog.dismiss()
        }
        sheet?.dismiss()
        sheet = dialog
        dialog.show()
    }

    private fun render(b: FragmentBookBinding, s: BookingState) {
        val locked = s.id != null || s.busy
        syncingSpinners = true
        if (b.pickup.selectedItemPosition != s.draft.pickup) b.pickup.setSelection(s.draft.pickup)
        if (b.destination.selectedItemPosition != s.draft.destination) b.destination.setSelection(s.draft.destination)
        syncingSpinners = false

        b.pickup.isEnabled = !locked
        b.destination.isEnabled = !locked
        b.chooseRide.isEnabled = !locked
        b.preview.isEnabled = !locked

        val ride = rides[s.draft.ride]
        val paxLabel = if (s.draft.passengers == 1) "1 passenger" else "${s.draft.passengers} passengers"
        b.rideSummary.text = "${ride.label} - $paxLabel"

        val route = s.route
        if (route == null) {
            b.routeSummary.text = "No route previewed yet."
            b.book.isEnabled = false
            drawMap(b, emptyList())
        } else {
            val estFare = fare(ride.base, route.metres)
            val mins = (route.seconds + 59) / 60
            b.routeSummary.text = String.format(
                Locale.US,
                "%d m, ~%d min, est. %,d won (%s)",
                route.metres, mins, estFare, route.source
            )
            b.book.isEnabled = !s.busy && s.id == null
            drawMap(b, route.points)
        }

        b.bookingStatus.text = s.message
        val trip = s.trip
        if (s.id == null) {
            b.tripStatus.text = "No active request."
            b.cancel.isEnabled = false
            b.newBooking.isEnabled = false
        } else {
            val st = trip?.status ?: "PENDING_OR_UNKNOWN"
            val driverPart = trip?.driver?.takeIf { it.isNotBlank() }?.let { " | Driver: $it" } ?: ""
            val farePart = trip?.fareWon?.takeIf { it > 0 }?.let { String.format(Locale.US, " | Fare: %,d won", it) } ?: ""
            val notePart = trip?.note?.takeIf { it.isNotBlank() }?.let { " | $it" } ?: ""
            b.tripStatus.text = "ID: ${s.id} | Status: $st$driverPart$farePart$notePart"
            b.cancel.isEnabled = !s.busy && canCancel(trip?.status ?: "SEARCHING")
            b.newBooking.isEnabled = !s.busy && trip?.status in terminalStatuses
        }
    }

    private fun drawMap(b: FragmentBookBinding, points: List<Place>) {
        b.map.overlays.clear()
        if (points.size >= 2) {
            val geoPoints = points.map { GeoPoint(it.lat, it.lon) }
            val line = Polyline().apply { setPoints(geoPoints) }
            b.map.overlays.add(line)

            val startMarker = Marker(b.map).apply {
                position = geoPoints.first()
                title = points.first().label
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            }
            val endMarker = Marker(b.map).apply {
                position = geoPoints.last()
                title = points.last().label
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            }
            b.map.overlays.add(startMarker)
            b.map.overlays.add(endMarker)

            val box = BoundingBox.fromGeoPoints(geoPoints)
            b.map.post {
                if (binding != null) {
                    b.map.zoomToBoundingBox(box, false, 60)
                }
            }
        } else {
            b.map.controller.setZoom(15.0)
            b.map.controller.setCenter(GeoPoint(35.8527, 128.4790))
        }
        b.map.invalidate()
    }

    override fun onResume() {
        super.onResume()
        binding?.map?.onResume()
    }

    override fun onPause() {
        binding?.map?.onPause()
        super.onPause()
    }

    override fun onDestroyView() {
        sheet?.dismiss()
        sheet = null
        binding?.map?.onDetach()
        binding = null
        super.onDestroyView()
    }
    private fun applyLargeText(b: FragmentBookBinding, large: Boolean) {
        val sp = if (large) 20f else 16f
        b.rideSummary.textSize = sp
        b.routeSummary.textSize = sp
        b.bookingStatus.textSize = sp
        b.tripStatus.textSize = sp
    }
}