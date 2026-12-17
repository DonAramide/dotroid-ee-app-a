package com.dotroid.ee.integrationlab.securitytests

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.dotroid.ee.integrationlab.common.ConsoleLine
import com.dotroid.ee.integrationlab.common.ConsoleScreen
import com.dotroid.ee.integrationlab.ipc.GatewayHost
import com.dotroid.ee.integrationlab.model.PrivilegeMatrix

class SecurityFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val console = ConsoleScreen(inflater.inflate(com.dotroid.ee.integrationlab.common.R.layout.screen_console, container, false))
        val role = (requireActivity().application as GatewayHost).clientRole
        console.title.text = "Security qualification"
        console.body.text = "This install is $role. Companion ids: com.dotroid.ee.integrationlab, com.dotroid.ee.integrationlab.partner, com.dotroid.ee.integrationlab.untrusted. Privilege results stay BLOCKED until App B can enforce them. Certificate checks are not disabled."
        console.input.visibility = View.GONE
        console.primary.visibility = View.GONE
        console.secondary.visibility = View.GONE
        console.tertiary.visibility = View.GONE
        console.extra.visibility = View.GONE
        console.adapter.submit(PrivilegeMatrix.rows.map { row ->
            ConsoleLine(row.id, "${row.id} · ${row.privileges}", "${row.status} · ${row.expected}", ConsoleLine.Tone.WARNING)
        })
        return console.root
    }
}
