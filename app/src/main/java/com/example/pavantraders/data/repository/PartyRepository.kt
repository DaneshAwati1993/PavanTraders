
package com.example.pavantraders.data.repository

import com.example.pavantraders.data.database.Party
import com.example.pavantraders.data.database.PartyDao
import kotlinx.coroutines.flow.Flow

class PartyRepository(
    private val partyDao: PartyDao
) {

    fun getAllParties(): Flow<List<Party>> =
        partyDao.getAllParties()

    fun getPartiesByType(
        type: String
    ): Flow<List<Party>> =
        partyDao.getPartiesByType(type)

    fun getActivePartiesByType(
        type: String
    ): Flow<List<Party>> =
        partyDao.getActivePartiesByType(type)

    fun searchParties(
        type: String,
        search: String
    ): Flow<List<Party>> =
        partyDao.searchParties(type, search)

    suspend fun addParty(party: Party): Long {

        require(party.partyName.isNotBlank()) {
            "Name is required"
        }

        require(
            party.partyType == "CUSTOMER" ||
                    party.partyType == "SUPPLIER"
        ) {
            "Invalid party type"
        }

        require(party.partyCode.isNotBlank()) {
            "Party code is required"
        }

        require(party.openingBalance >= 0) {
            "Opening balance cannot be negative"
        }

        require(
            partyDao.partyCodeExists(party.partyCode) == 0
        ) {
            "Party code already exists"
        }

        return partyDao.insertPartyWithOpeningLedger(party)
    }

    suspend fun updateParty(party: Party) {

        require(party.partyName.isNotBlank()) {
            "Name is required"
        }

        require(party.openingBalance >= 0) {
            "Opening balance cannot be negative"
        }

        require(
            partyDao.partyCodeExists(
                party.partyCode,
                party.id
            ) == 0
        ) {
            "Party code already exists"
        }

        partyDao.updateParty(party)
    }

    suspend fun setPartyStatus(
        id: Long,
        active: Boolean
    ) {
        partyDao.setPartyStatus(id, active)
    }

    suspend fun getParty(id: Long): Party? =
        partyDao.getPartyById(id)
}
