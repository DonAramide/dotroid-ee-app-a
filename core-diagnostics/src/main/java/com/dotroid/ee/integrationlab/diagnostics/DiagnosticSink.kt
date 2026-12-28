package com.dotroid.ee.integrationlab.diagnostics

import com.dotroid.ee.integrationlab.model.IpcDiagnostic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface DiagnosticSink {
    suspend fun record(entry: IpcDiagnostic)
}

class MemoryDiagnosticSink : DiagnosticSink {
    private val entries = ArrayDeque<IpcDiagnostic>()
    private val mutable = MutableStateFlow<List<IpcDiagnostic>>(emptyList())
    val records: StateFlow<List<IpcDiagnostic>> = mutable.asStateFlow()

    override suspend fun record(entry: IpcDiagnostic) {
        synchronized(entries) {
            entries.addFirst(entry)
            while (entries.size > 400) entries.removeLast()
            mutable.value = entries.toList()
        }
    }

    fun clear() {
        synchronized(entries) {
            entries.clear()
            mutable.value = emptyList()
        }
    }
}
