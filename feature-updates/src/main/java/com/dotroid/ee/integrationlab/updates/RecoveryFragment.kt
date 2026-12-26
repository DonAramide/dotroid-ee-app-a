package com.dotroid.ee.integrationlab.updates

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.model.Money
import com.dotroid.ee.integrationlab.storage.StorageHost
import com.dotroid.ee.integrationlab.updates.databinding.FragmentRecoveryBinding
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class RecoveryFragment : Fragment() {
    private var binding: FragmentRecoveryBinding? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentRecoveryBinding.inflate(inflater, container, false)
        return binding!!.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding?.recoveryRefresh?.setOnClickListener { render() }
        render()
    }

    private fun render() {
        viewLifecycleOwner.lifecycleScope.launch {
            val requests = (requireActivity().application as StorageHost).database.evidence().requests()
            val unresolved = requests.filter { !it.authoritative || it.lastStatus !in setOf("APPROVED", "DECLINED", "CANCELLED") }
            binding?.recoveryList?.text = if (unresolved.isEmpty()) {
                "No unresolved payment records."
            } else {
                unresolved.joinToString("\n\n") { row ->
                    val amount = runCatching { Money.formatMinor(row.amountMinor, row.currency) }
                        .getOrDefault("${row.amountMinor} ${row.currency}")
                    val whenText = DateFormat.getDateTimeInstance().format(Date(row.createdEpochMs))
                    listOf(
                        amount,
                        "Date: $whenText",
                        "Status: ${row.lastStatus}",
                        "Recovery: status inquiry required before any new payment",
                        "Status inquiry: available",
                    ).joinToString("\n")
                }
            }
            val gateway = (requireActivity().application as GatewayHost).gateway
            unresolved.firstOrNull()?.let { gateway.queryStatus(it.requestId) }
        }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
