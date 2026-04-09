package org.example.model.yandexmetro

import kotlinx.serialization.Serializable

@Serializable
data class SchemaDto(
    val schemeData: SchemeDataDto
)

@Serializable
data class SchemeDataDto(
    val stations: List<StationDto>,
    val links: List<LinkDto>,
    val lines: List<LineDto>,
)

@Serializable
data class StationDto(
    val name: String,
    val stops: List<StopDto>,
    val coordinates: List<Double>,
)

@Serializable
data class StopDto(
    val nodeId: String,
    val lineId: String,
)

@Serializable
data class LinkDto(
    val fromNodeId: String,
    val toNodeId: String,
    val time: Int,
    val lineIds: List<String?>,
)

@Serializable
data class LineDto(
    val id: String,
    val service: ServiceDto,
)

@Serializable
data class ServiceDto(
    val id: String,
    val attributes: AttributesDto,
)

@Serializable
data class AttributesDto(
    val shortName: String,
    val name: String,
)