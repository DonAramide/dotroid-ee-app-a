package com.dotroid.ee.integrationlab.storage

interface StorageHost {
    val database: AppDatabase
    val preferences: PreferenceRepository
}
