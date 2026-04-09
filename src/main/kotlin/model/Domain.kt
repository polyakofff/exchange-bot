package org.example.model

data class City(
    val name: String,
    val code: String,
    val bankiRegion: String,
)

data class Currency(
    val name: String,
    val code: String,
    val bankiId: Int,
)

enum class Operation(val type: String) {
    BUY("buy"), SELL("sell");

    companion object {
        fun get(type: String): Operation? = entries.find { it.type == type }
    }
}