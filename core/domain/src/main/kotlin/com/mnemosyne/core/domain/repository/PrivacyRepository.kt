package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.ExportResult

interface PrivacyRepository {
    /** Exports every table to a local JSON document the user owns. */
    suspend fun exportAll(): ExportResult

    /** Irreversibly destroys all local data (database + media files). */
    suspend fun wipeAll()
}
