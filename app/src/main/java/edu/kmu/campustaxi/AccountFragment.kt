package edu.kmu.campustaxi

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import edu.kmu.campustaxi.databinding.FragmentAccountBinding
import kotlinx.coroutines.launch

class AccountFragment : Fragment(R.layout.fragment_account) {
    private val model: BookingModel by viewModels()
    private var binding: FragmentAccountBinding? = null
    private var syncingSwitch = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val b = FragmentAccountBinding.bind(view)
        binding = b

        val app = requireActivity().application as TaxiApp
        val user = app.auth.currentUser
        b.signedInEmail.text = "Email: ${user?.email ?: "-"}"
        b.signedInUid.text = "UID: ${user?.uid ?: model.uid}"

        b.largeTextSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (!syncingSwitch) model.large(isChecked)
        }

        b.signOut.setOnClickListener {
            app.auth.signOut()
            startActivity(
                Intent(requireContext(), AuthActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
            requireActivity().finish()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.largeText.collect { enabled ->
                    syncingSwitch = true
                    b.largeTextSwitch.isChecked = enabled
                    syncingSwitch = false
                    applyLabelSize(b, enabled)
                }
            }
        }
    }

    private fun applyLabelSize(b: FragmentAccountBinding, large: Boolean) {
        val labelSp = if (large) 20f else 16f
        b.signedInEmail.textSize = labelSp
        b.signedInUid.textSize = labelSp
        b.accountNote.textSize = labelSp
        b.largeTextSwitch.textSize = labelSp
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}