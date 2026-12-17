package com.dotroid.ee.integrationlab.common

import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.widget.AppCompatButton
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class ConsoleScreen(val root: View) {
    val title: TextView = root.findViewById(R.id.console_title)
    val body: TextView = root.findViewById(R.id.console_body)
    val input: EditText = root.findViewById(R.id.console_input)
    val primary: AppCompatButton = root.findViewById(R.id.console_primary)
    val secondary: AppCompatButton = root.findViewById(R.id.console_secondary)
    val tertiary: AppCompatButton = root.findViewById(R.id.console_tertiary)
    val extra: AppCompatButton = root.findViewById(R.id.console_extra)
    val list: RecyclerView = root.findViewById(R.id.console_list)
    val adapter = ConsoleLineAdapter()

    init {
        list.layoutManager = LinearLayoutManager(root.context)
        list.adapter = adapter
    }
}
