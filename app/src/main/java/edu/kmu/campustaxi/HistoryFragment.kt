package edu.kmu.campustaxi

import edu.kmu.campustaxi.databinding.FragmentHistoryBinding
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import com.google.gson.Gson
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class HistoryFragment : Fragment() {
    private val model: BookingModel by activityViewModels()
    private val gson = Gson()
    private var largeTextEnabled = false
    private var applyInfoSize: ((Boolean) -> Unit)? = null
    private var refreshAdapter: (() -> Unit)? = null

    override fun onCreateView(i: LayoutInflater, c: ViewGroup?, s: Bundle?): View {
        val b = FragmentHistoryBinding.inflate(i, c, false)
        val root = b.root
        val tabs = b.tabs
        val info = b.info
        val list = b.historyList



        list.layoutManager = LinearLayoutManager(requireContext())
        val adapter = HistoryAdapter({ row -> receipt(row) }, { largeTextEnabled })
        list.adapter = adapter
        var all = emptyList<HistoryRow>()

        fun update() {
            val visible = all.filter {
                (gson.fromJson(it.tripJson, Trip::class.java).status == "COMPLETED") ==
                        (tabs.selectedTabPosition == 0)
            }
            adapter.rows = visible
            adapter.notifyDataSetChanged()
            info.text = if (visible.isEmpty()) "No records in this tab." else "${visible.size} record(s) saved on this device."
        }

        applyInfoSize = { large ->
            info.textSize = if (large) 20f else 16f
        }
        refreshAdapter = { adapter.notifyDataSetChanged() }

        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(t: TabLayout.Tab?) { update() }
            override fun onTabUnselected(t: TabLayout.Tab?) {}
            override fun onTabReselected(t: TabLayout.Tab?) {}
        })
        collectRows = { all = it; update() }
        return root
    }

    private var collectRows: ((List<HistoryRow>) -> Unit)? = null

    override fun onViewCreated(v: View, s: Bundle?) {
        super.onViewCreated(v, s)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    model.history.collect { collectRows?.invoke(it) }
                }
                launch {
                    model.largeText.collect { enabled ->
                        largeTextEnabled = enabled
                        applyInfoSize?.invoke(enabled)
                        refreshAdapter?.invoke()
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        collectRows = null
        applyInfoSize = null
        refreshAdapter = null
        super.onDestroyView()
    }

    private fun receipt(row: HistoryRow) {
        val request = gson.fromJson(row.requestJson, Request::class.java)
        val trip = gson.fromJson(row.tripJson, Trip::class.java)
        val details = "Trip: ${row.id}\n${request.pickup}\nTo: ${request.destination}\nRide: ${request.rideId}\nStatus: ${trip.status}\nSaved: ${DateFormat.getDateTimeInstance().format(Date(row.savedAt))}\n" +
                if (trip.status == "COMPLETED") "Accepted fare: ${trip.fareWon} KRW\nDEMO payment: ${if (row.paid) "Paid" else "Pending"}\nNo money is charged."
                else "No payment or receipt for this outcome."
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle("Trip record")
            .setMessage(details)
            .setNegativeButton("Close", null)
        if (trip.status == "COMPLETED" && !row.paid) {
            dialog.setPositiveButton("Simulate paid") { _, _ -> model.pay(row, false) }
            dialog.setNeutralButton("Simulate failure") { _, _ ->
                model.pay(row, true)
                Toast.makeText(requireContext(), "Demo payment failed. Reopen this record to retry.", Toast.LENGTH_LONG).show()
            }
        }
        dialog.show()
    }
}

class HistoryAdapter(
    private val open: (HistoryRow) -> Unit,
    private val isLargeText: () -> Boolean
) : RecyclerView.Adapter<HistoryAdapter.Holder>() {
    var rows = emptyList<HistoryRow>()
    class Holder(val text: TextView) : RecyclerView.ViewHolder(text)

    override fun onCreateViewHolder(parent: ViewGroup, type: Int) = Holder(
        LayoutInflater.from(parent.context).inflate(R.layout.item_history, parent, false) as TextView
    )

    override fun getItemCount() = rows.size

    override fun onBindViewHolder(h: Holder, pos: Int) {
        val row = rows[pos]
        val trip = Gson().fromJson(row.tripJson, Trip::class.java)
        h.text.textSize = if (isLargeText()) 20f else 16f
        h.text.text = "${trip.status} - ${if (row.paid) "Demo paid" else "Open details"}\n${row.id.take(12)}..."
        h.text.setOnClickListener { open(row) }
    }
}